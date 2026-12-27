package internbridge.service;

import internbridge.exception.DataStorageException;
import internbridge.exception.SourceUnavailableException;
import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.model.SourceReference;
import internbridge.model.SourceState;
import internbridge.source.FetchResult;
import internbridge.source.OpportunitySource;
import internbridge.storage.Repository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * Collects from the sources, one after another, and remembers how far it
 * came. It knows only the interface OpportunitySource, never a real source.
 */
public class CollectionService {
    private static final int MAX_ROUNDS = 100;   // a source must come to an end

    private final Repository<RawAnnouncement> announcements;
    private final Repository<Opportunity> opportunities;
    private final Repository<SourceState> states;
    private final OpportunityProcessor processor;

    public CollectionService(Repository<RawAnnouncement> announcements,
            Repository<Opportunity> opportunities, Repository<SourceState> states) {
        this.announcements = announcements;
        this.opportunities = opportunities;
        this.states = states;
        this.processor = new OpportunityProcessor(announcements, opportunities);
    }

    /** A source that fails does not stop the ones after it. */
    public List<SourceState> collectAll(List<OpportunitySource> sources)
            throws DataStorageException {
        List<SourceState> reports = new ArrayList<>();
        for (OpportunitySource source : sources) {
            reports.add(collect(source));
        }
        return reports;
    }

    /**
     * One run for one source. If the source fails, everything we have stays
     * as it is, and the bookmark stays too. So the next run simply asks for
     * the same things again.
     */
    public SourceState collect(OpportunitySource source) throws DataStorageException {
        SourceState state = findState(source.getName());
        state.startRun(LocalDateTime.now());
        try {
            boolean more = true;
            for (int round = 1; more && round <= MAX_ROUNDS; round++) {
                FetchResult result = source.fetch(state.getBookmark());
                if (round == 1) {
                    state.checkForLoss(result.getHoursKept(), LocalDateTime.now());
                }
                saveBatch(source, state, result);
                more = result.hasMore();
            }
            state.succeed(LocalDateTime.now());
        } catch (SourceUnavailableException e) {
            state.setProblem(e.getMessage());
        } catch (RuntimeException e) {
            // Only the kind of mistake: its text could hold a secret address.
            state.setProblem("There is a mistake in this source: "
                    + e.getClass().getSimpleName());
        }
        // Also after a failure: older announcements may still be waiting.
        for (RawAnnouncement each : processor.processWaiting()) {
            state.addHandled(each.getStatus());
        }
        states.save(state);
        return state;
    }

    /**
     * The order is important. The bookmark is stored after the announcements.
     * If the computer stops in between, we get the same ones again, and they
     * are recognized by their ID. The other way round, they would be lost.
     */
    private void saveBatch(OpportunitySource source, SourceState state, FetchResult result)
            throws DataStorageException, SourceUnavailableException {
        List<RawAnnouncement> incoming = new ArrayList<>();
        for (RawAnnouncement each : result.getAnnouncements()) {
            if (!result.getWithdrawnIds().contains(each.getId())) {
                incoming.add(each);
            }
        }
        for (String notice : result.getNotices()) {
            state.addNotice(notice);
        }
        int newOrEdited = processor.receive(incoming);
        state.addReceived(incoming.size(), newOrEdited, result.getUnreadable());
        state.addWithdrawn(deleteWithdrawn(result.getWithdrawnIds()));
        if (result.isCompleteList()) {
            closeMissing(source.getName(), incoming, state);
        }
        state.setBookmark(result.getNextBookmark());
        states.save(state);
        source.onSaved(incoming);
    }

    /** A new state when we have none. A damaged one is reported, not replaced. */
    private SourceState findState(String sourceName) throws DataStorageException {
        SourceState state = states.findById(sourceName);
        if (state == null) {
            return new SourceState(sourceName);
        }
        try {
            state.getLastTry();
            state.getLastSuccess();
            return state;
        } catch (RuntimeException e) {
            throw new DataStorageException("What we remember about " + sourceName
                    + " is damaged. The file was left unchanged.", e);
        }
    }

    // ---------- Announcements that are gone ----------

    /**
     * The source offers a complete list, so what is missing in it is over.
     * The listing stays, for students who saved it, but it is closed. One
     * that comes back is opened again.
     */
    private void closeMissing(String sourceName, List<RawAnnouncement> offered,
                              SourceState state) throws DataStorageException {
        HashSet<String> offeredIds = new HashSet<>();
        for (RawAnnouncement each : offered) {
            offeredIds.add(each.getId());
        }
        HashSet<String> stillOffered = new HashSet<>();   // listing IDs
        HashSet<String> gone = new HashSet<>();
        for (RawAnnouncement each : announcements.findAll()) {
            if (each.getSourceName().equals(sourceName)) {
                HashSet<String> group = offeredIds.contains(each.getId()) ? stillOffered : gone;
                group.addAll(each.getOpportunityIds());
            }
        }
        List<Opportunity> toClose = new ArrayList<>();
        List<Opportunity> toOpen = new ArrayList<>();
        int open = 0;
        for (Opportunity listing : opportunities.findAll()) {
            boolean isClosed = listing.getClosedOn() != null;
            if (stillOffered.contains(listing.getId())) {
                open++;
                if (isClosed) {
                    listing.setClosedOn(null);
                    toOpen.add(listing);
                }
            } else if (gone.contains(listing.getId()) && !isClosed
                    && isOnlyFrom(sourceName, listing)) {
                listing.setClosedOn(LocalDate.now());
                toClose.add(listing);
            }
        }
        if (toClose.size() > open) {
            // More than half is suddenly missing. That is probably a mistake
            // in the file, so we wait and tell somebody.
            state.setProblem(toClose.size() + " listings are missing at once. "
                    + "They were not closed, because the list may be wrong.");
            toClose.clear();
        }
        state.addClosed(toClose.size());
        toClose.addAll(toOpen);
        if (!toClose.isEmpty()) {
            opportunities.saveAll(toClose);
        }
    }

    /** Another source may still announce it. Then it is not over. */
    private boolean isOnlyFrom(String sourceName, Opportunity listing) {
        for (SourceReference source : listing.getSources()) {
            if (!source.getSourceName().equals(sourceName)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Some sources ask us to delete an announcement, for example because an
     * employer wants that. This is the only place where one is deleted.
     */
    private int deleteWithdrawn(List<String> ids) throws DataStorageException {
        int count = 0;
        for (String id : ids) {
            RawAnnouncement announcement = announcements.findById(id);
            if (announcement == null) {
                continue;
            }
            announcements.delete(id);
            for (String listingId : announcement.getOpportunityIds()) {
                Opportunity listing = opportunities.findById(listingId);
                if (listing == null) {
                    continue;
                }
                if (isUsedByAnother(listingId)) {
                    listing.removeSource(announcement.getShownSource(), announcement.getLink());
                    opportunities.save(listing);
                } else {
                    separateCopiesOf(listingId);
                    opportunities.delete(listingId);
                }
            }
            count++;
        }
        return count;
    }

    /** A copy must not point to a listing that is gone. It is shown again. */
    private void separateCopiesOf(String mainId) throws DataStorageException {
        List<Opportunity> changed = new ArrayList<>();
        for (Opportunity each : opportunities.findAll()) {
            if (mainId.equals(each.getJoinedTo())) {
                each.separate();
                changed.add(each);
            }
        }
        if (!changed.isEmpty()) {
            opportunities.saveAll(changed);
        }
    }

    private boolean isUsedByAnother(String listingId) throws DataStorageException {
        for (RawAnnouncement each : announcements.findAll()) {
            if (each.getOpportunityIds().contains(listingId)) {
                return true;
            }
        }
        return false;
    }

    /** What we remember about every source, for the screen. */
    public List<SourceState> findStates() throws DataStorageException {
        List<SourceState> found = new ArrayList<>();
        for (SourceState each : states.findAll()) {
            found.add(findState(each.getId()));
        }
        return found;
    }
}
