package internbridge.service;

import internbridge.exception.DataStorageException;
import internbridge.model.Audience;
import internbridge.model.Opportunity;
import internbridge.model.OpportunityType;
import internbridge.model.RawAnnouncement;
import internbridge.model.SourceReference;
import internbridge.model.WorkArrangement;
import internbridge.storage.Repository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Leads an announcement through all the steps and stores the results.
 *
 * It does not know where an announcement came from. It also contains no
 * rules about text: each step has its own class.
 */
public class OpportunityProcessor {
    private static final int MAX_FACT_LENGTH = 200;

    private final Repository<RawAnnouncement> announcements;
    private final Repository<Opportunity> opportunities;
    private final OpportunityExtractor extractor;
    private final OpportunityClassifier classifier = new OpportunityClassifier();
    private final OpportunityValidator validator = new OpportunityValidator();
    private final DuplicateDetector detector = new DuplicateDetector();
    private final SuspicionDetector suspicion = new SuspicionDetector();

    public OpportunityProcessor(Repository<RawAnnouncement> announcements,
                                Repository<Opportunity> opportunities) {
        this(announcements, opportunities, new OpportunityExtractor());
    }

    /** Overloaded, so another extractor can be used, for example in a test. */
    public OpportunityProcessor(Repository<RawAnnouncement> announcements,
            Repository<Opportunity> opportunities, OpportunityExtractor extractor) {
        this.announcements = announcements;
        this.opportunities = opportunities;
        this.extractor = extractor;
    }

    // ---------- Step 1: keep the original ----------

    /**
     * Stores announcements before anything else is done with them. One that
     * we already have is ignored, unless its text was edited. Returns how
     * many are new or edited.
     */
    public int receive(List<RawAnnouncement> incoming) throws DataStorageException {
        List<RawAnnouncement> known = announcements.findAll();
        List<RawAnnouncement> changed = new ArrayList<>();
        for (RawAnnouncement each : incoming) {
            RawAnnouncement old = findAnnouncement(known, each.getId());
            if (old == null) {
                known.add(each);
                changed.add(each);
            } else if (old.updateFrom(each)) {
                changed.add(old);
            }
        }
        if (!changed.isEmpty()) {
            announcements.saveAll(changed);
        }
        return changed.size();
    }

    private RawAnnouncement findAnnouncement(List<RawAnnouncement> list, String id) {
        for (RawAnnouncement each : list) {
            if (each.getId().equals(id)) {
                return each;
            }
        }
        return null;
    }

    // ---------- Steps 2 to 6 ----------

    /**
     * Processes everything that is waiting and returns those announcements.
     *
     * The listings are stored first and the announcements after them. If the
     * computer stops in between, the announcements are still waiting, and
     * doing them again gives the same listing IDs. So nothing is lost and
     * nothing is doubled.
     */
    public List<RawAnnouncement> processWaiting() throws DataStorageException {
        List<Opportunity> known = opportunities.findAll();
        checkNotDamaged(known);
        List<RawAnnouncement> handled = new ArrayList<>();
        List<Opportunity> changed = new ArrayList<>();
        for (RawAnnouncement each : announcements.findAll()) {
            if (!each.isWaiting()) {
                continue;
            }
            each.startAttempt();
            try {
                process(each, known, changed);
            } catch (RuntimeException e) {
                // One strange announcement must not stop the others. It stays
                // stored and is tried again the next time.
                each.fail("Processing failed: " + e);
            }
            handled.add(each);
        }
        if (!changed.isEmpty()) {
            opportunities.saveAll(changed);
        }
        if (!handled.isEmpty()) {
            announcements.saveAll(handled);
        }
        return handled;
    }

    private void process(RawAnnouncement raw, List<Opportunity> known,
                         List<Opportunity> changed) {
        LocalDate announced = (raw.getPublishedOn() == null)
                ? raw.getCollectedOn() : raw.getPublishedOn();
        String demand = suspicion.findDemand(raw.getText());
        String mention = suspicion.findMention(raw.getText());
        String moneyProblem = (demand == null) ? null : "It may ask for money: '" + demand + "'";
        List<String> ids = new ArrayList<>();
        for (Opportunity candidate : extractor.extract(raw)) {
            markProblems(raw, candidate, classifier.classify(candidate));
            markProblems(raw, candidate, validator.check(candidate, announced));
            if (raw.isFactsOnly()) {
                keepOnlyFacts(candidate);
            }
            if (demand == null && mention != null) {
                markProblem(raw, candidate, "a fee is mentioned: '" + mention + "'");
            }
            Opportunity stored = store(raw, candidate, known, moneyProblem);
            changed.add(stored);
            ids.add(stored.getId());
        }
        raw.finish(ids);
    }

    /**
     * For texts that we may read but not publish again. The description
     * keeps only the type and how to apply, and long conditions are cut. The
     * student finds the rest behind the original link.
     */
    private void keepOnlyFacts(Opportunity opportunity) {
        String description = opportunity.getDescription();
        String facts = "";
        if (description != null) {
            for (String line : description.split("\n")) {
                if (line.startsWith(OpportunityExtractor.TYPE_LINE)
                        || line.startsWith(OpportunityExtractor.APPLY_LINE)) {
                    facts += (facts.isEmpty() ? "" : "\n") + shorten(line);
                }
            }
        }
        opportunity.setDescription(facts);
        if (opportunity.getEligibility() != null) {
            opportunity.setEligibility(shorten(opportunity.getEligibility()));
        }
    }

    private String shorten(String text) {
        if (text.length() <= MAX_FACT_LENGTH) {
            return text;
        }
        return text.substring(0, MAX_FACT_LENGTH).trim() + " ... (see the original post)";
    }

    /** The student sees the listing with a note. It does not wait for approval. */
    private void markProblems(RawAnnouncement raw, Opportunity opportunity,
                              List<String> problems) {
        for (String problem : problems) {
            markProblem(raw, opportunity, problem);
        }
    }

    private void markProblem(RawAnnouncement raw, Opportunity opportunity, String problem) {
        opportunity.setNeedsReview(true);
        raw.addProblem(opportunity.getTitle() + ": " + problem);
    }

    /**
     * The only case in which a listing is not shown at once: it seems to ask
     * for money. If an administrator has already looked at exactly this
     * sentence and it was fine, the listing stays visible.
     */
    private void holdIfNeeded(RawAnnouncement raw, Opportunity listing, String moneyProblem) {
        if (moneyProblem == null) {
            if (listing.isHeld()) {
                markProblem(raw, listing, "it is still hidden, because an earlier text of "
                        + "this post asked for money");
            }
            return;
        }
        if (moneyProblem.equals(listing.getApprovedReason())) {
            return;
        }
        markProblem(raw, listing, moneyProblem + " (hidden until somebody checks it)");
        if (!listing.isHidden()) {
            listing.hold(moneyProblem, LocalDateTime.now());
        }
    }

    /** Updates the listing if we have it already. Otherwise adds a new one. */
    private Opportunity store(RawAnnouncement raw, Opportunity candidate,
                              List<Opportunity> known, String moneyProblem) {
        for (int i = 0; i < known.size(); i++) {
            if (known.get(i).getId().equals(candidate.getId())) {
                // The announcement was edited or is being tried again.
                keepWhatWeAdded(known.get(i), candidate);
                holdIfNeeded(raw, candidate, moneyProblem);
                known.set(i, candidate);
                return candidate;
            }
        }
        Opportunity same = detector.findSame(candidate, findComparable(known, moneyProblem));
        if (same != null && moneyProblem == null) {
            same = DuplicateDetector.findMain(same, known);   // students see that one
        }
        if (same != null) {
            addSourceAndMissingDetails(same, candidate);
            if (same.isHidden()) {
                markProblem(raw, same, "it is the same as a listing that is hidden");
            }
            return same;
        }
        Opportunity possible = detector.findSame(candidate, known);
        if (possible == null) {
            possible = detector.findPossible(candidate, known);
        }
        if (possible != null) {
            markProblem(raw, candidate, "it may be the same as '" + possible + "' ("
                    + possible.getId() + ")");
        }
        holdIfNeeded(raw, candidate, moneyProblem);
        known.add(candidate);
        return candidate;
    }

    /**
     * Which listings may take in a new announcement? A post that asks for
     * money must not hide a good listing, so it is not put together with a
     * visible one. And a good announcement must not disappear in a listing
     * that is only held because of another post.
     */
    private List<Opportunity> findComparable(List<Opportunity> known, String moneyProblem) {
        List<Opportunity> comparable = new ArrayList<>();
        for (Opportunity each : known) {
            boolean fits = (moneyProblem == null) ? !each.isHeld()
                    : each.isHidden() || moneyProblem.equals(each.getApprovedReason());
            if (fits) {
                comparable.add(each);
            }
        }
        return comparable;
    }

    /** An edited post must not lose other sources or become visible again. */
    private void keepWhatWeAdded(Opportunity old, Opportunity updated) {
        for (SourceReference source : old.getSources()) {
            updated.addSource(source);
        }
        updated.keepDecisionsOf(old);
    }

    /** What the first announcement stated is never changed by the second. */
    private void addSourceAndMissingDetails(Opportunity known, Opportunity other) {
        for (SourceReference source : other.getSources()) {
            known.addSource(source);
        }
        known.setClosedOn(null);   // it is offered again
        if (known.getOrganization() == null) {
            known.setOrganization(other.getOrganization());
        }
        if (known.getDescription() == null) {
            known.setDescription(other.getDescription());
        }
        if (known.getField() == null) {
            known.setField(other.getField());
        }
        if (known.getCity() == null) {
            known.setCity(other.getCity());
        }
        if (known.getCountry() == null) {
            known.setCountry(other.getCountry());
        }
        if (known.getDuration() == null) {
            known.setDuration(other.getDuration());
        }
        if (known.getEligibility() == null) {
            known.setEligibility(other.getEligibility());
        }
        if (known.getApplicationLink() == null) {
            known.setApplicationLink(other.getApplicationLink());
        }
        if (known.getDeadline() == null) {
            known.setDeadline(other.getDeadline());
            if (other.getDeadlineAsWritten() != null) {
                known.setDeadlineAsWritten(other.getDeadlineAsWritten());
            }
        }
        if (known.getType() == OpportunityType.OTHER) {
            known.setType(other.getType());
        }
        if (known.getArrangement() == WorkArrangement.NOT_STATED) {
            known.setArrangement(other.getArrangement());
        }
        if (known.getAudience() == Audience.NOT_STATED) {
            known.setAudience(other.getAudience());
        }
    }

    /** A damaged listing is not the fault of a new announcement. */
    private void checkNotDamaged(List<Opportunity> known) throws DataStorageException {
        for (Opportunity each : known) {
            try {
                each.getDeadline();
                each.getClosedOn();
                each.getTitle().trim();
            } catch (RuntimeException e) {
                throw new DataStorageException("The listing '" + each.getId()
                        + "' is damaged in the data file.", e);
            }
        }
    }

    /** What the announcement leaves out, for a report on the screen. */
    public List<String> findMissing(Opportunity opportunity) {
        return validator.findMissing(opportunity);
    }
}
