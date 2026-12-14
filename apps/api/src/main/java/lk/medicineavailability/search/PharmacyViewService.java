package lk.medicineavailability.search;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.medicineavailability.availability.AvailabilityFreshness;
import lk.medicineavailability.availability.AvailabilityStatus;
import lk.medicineavailability.platform.AppProperties;
import lk.medicineavailability.platform.NotFoundException;
import lk.medicineavailability.platform.PageResponse;
import lk.medicineavailability.search.repository.PharmacyAvailabilityRow;
import lk.medicineavailability.search.repository.PharmacyViewRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The public page of one pharmacy. Pharmacies that are not approved look the same as missing ones. */
@Service
public class PharmacyViewService {

    private static final String NOT_FOUND_CODE = "PHARMACY_NOT_FOUND";
    private static final String NOT_FOUND_MESSAGE = "Pharmacy not found.";

    private final PharmacyViewRepository repository;
    private final AppProperties properties;
    private final Clock clock;

    public PharmacyViewService(PharmacyViewRepository repository, AppProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PharmacyDetailsResponse getPharmacy(UUID pharmacyId) {
        return repository.findApproved(pharmacyId).orElseThrow(PharmacyViewService::notFound);
    }

    @Transactional(readOnly = true)
    public PageResponse<PharmacyAvailabilityResponse> listAvailability(UUID pharmacyId, int page, int size) {
        if (!repository.isApproved(pharmacyId)) {
            throw notFound();
        }
        Instant now = clock.instant();
        List<PharmacyAvailabilityResponse> content = repository
                .findListedMedicines(pharmacyId, size, (long) page * size)
                .stream()
                .map(row -> toResponse(row, now))
                .toList();
        return PageResponse.of(content, page, size, repository.countListedMedicines(pharmacyId));
    }

    private PharmacyAvailabilityResponse toResponse(PharmacyAvailabilityRow row, Instant now) {
        var status = AvailabilityFreshness.resolve(
                AvailabilityStatus.valueOf(row.storedStatus()),
                row.lastConfirmedAt(),
                now,
                properties.availabilityFreshness());
        return new PharmacyAvailabilityResponse(
                row.medicineId(), row.medicineName(), row.strength(), row.dosageForm(), status,
                row.lastConfirmedAt());
    }

    private static NotFoundException notFound() {
        return new NotFoundException(NOT_FOUND_CODE, NOT_FOUND_MESSAGE);
    }
}
