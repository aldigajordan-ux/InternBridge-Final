package internbridge.service;

import java.util.ArrayList;
import java.util.List;

/**
 * What can be chosen in the filters, collected from the listings that
 * students can see. So a list never offers a country without a listing.
 */
public class FilterChoices {
    private final List<String> countries;
    private final List<String> fields;
    private final List<String> organizations;
    private final List<String> sources;

    FilterChoices(List<String> countries, List<String> fields,
            List<String> organizations, List<String> sources) {
        this.countries = countries;
        this.fields = fields;
        this.organizations = organizations;
        this.sources = sources;
    }

    public List<String> getCountries() {
        return new ArrayList<>(countries);
    }

    public List<String> getFields() {
        return new ArrayList<>(fields);
    }

    public List<String> getOrganizations() {
        return new ArrayList<>(organizations);
    }

    public List<String> getSources() {
        return new ArrayList<>(sources);
    }
}
