package lk.medicineavailability.search;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import lk.medicineavailability.availability.AvailabilityFreshness;
import lk.medicineavailability.availability.AvailabilityStatus;
import lk.medicineavailability.platform.AppProperties;
import lk.medicineavailability.platform.PageResponse;
import lk.medicineavailability.search.repository.SearchRepository;
import lk.medicineavailability.search.repository.SearchRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public search for the pharmacies that list a medicine. Read-only. */
@Service
public class SearchService {

    private static final String ANY = "%";

    private final SearchRepository repository;
    private final AppProperties properties;
    private final Clock clock;

    public SearchService(SearchRepository repository, AppProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @param medicine part of a medicine name or generic name
     * @param location part of a locality or district name; blank means everywhere
     */
    @Transactional(readOnly = true)
    public PageResponse<SearchResultResponse> search(String medicine, String location, int page, int size) {
        String medicinePattern = containsPattern(medicine);
        String locationPattern = location.isBlank() ? ANY : containsPattern(location);
        Instant now = clock.instant();
        Instant cutoff = now.minus(properties.availabilityFreshness());

        List<SearchResultResponse> content = repository
                .find(medicinePattern, locationPattern, cutoff, size, (long) page * size)
                .stream()
                .map(row -> toResponse(row, now))
                .toList();
        return PageResponse.of(content, page, size, repository.count(medicinePattern, locationPattern));
    }

    private SearchResultResponse toResponse(SearchRow row, Instant now) {
        var status = AvailabilityFreshness.resolve(
                AvailabilityStatus.valueOf(row.storedStatus()),
                row.lastConfirmedAt(),
                now,
                properties.availabilityFreshness());
        return new SearchResultResponse(
                row.pharmacyId(), row.pharmacyName(), row.address(), row.localityName(), row.districtName(),
                row.medicineId(), row.medicineName(), row.strength(), row.dosageForm(), status,
                row.lastConfirmedAt());
    }

    // The typed text is data, not a pattern: escape the LIKE wildcards so "%" matches only "%".
    private static String containsPattern(String text) {
        String escaped = text.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
