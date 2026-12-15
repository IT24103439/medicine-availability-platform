package lk.medicineavailability.availability;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lk.medicineavailability.availability.domain.Availability;
import lk.medicineavailability.availability.domain.AvailabilityId;
import lk.medicineavailability.availability.repository.AvailabilityRepository;
import lk.medicineavailability.catalog.CatalogService;
import lk.medicineavailability.catalog.MedicineResponse;
import lk.medicineavailability.pharmacy.ManagedPharmacy;
import lk.medicineavailability.pharmacy.PharmacyService;
import lk.medicineavailability.platform.AppProperties;
import lk.medicineavailability.platform.NotFoundException;
import lk.medicineavailability.platform.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pharmacy staff keep their own pharmacy's availability up to date. The pharmacy is always the one
 * the signed-in person manages, and it must be approved (ADR 0005).
 */
@Service
public class AvailabilityService {

    // The least recently confirmed first, so the entries that need attention are at the top.
    private static final Sort NEEDS_CONFIRMING_FIRST = Sort.by("lastConfirmedAt", "id.medicineId");

    private final AvailabilityRepository repository;
    private final PharmacyService pharmacyService;
    private final CatalogService catalogService;
    private final AppProperties properties;
    private final Clock clock;

    public AvailabilityService(
            AvailabilityRepository repository,
            PharmacyService pharmacyService,
            CatalogService catalogService,
            AppProperties properties,
            Clock clock) {
        this.repository = repository;
        this.pharmacyService = pharmacyService;
        this.catalogService = catalogService;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<AvailabilityItemResponse> list(String subject, int page, int size) {
        ManagedPharmacy mine = pharmacyService.requireOwnApproved(subject);
        Page<Availability> result =
                repository.findByIdPharmacyId(mine.pharmacyId(), PageRequest.of(page, size, NEEDS_CONFIRMING_FIRST));
        Map<UUID, MedicineResponse> medicines = catalogService
                .findMedicines(result.stream().map(entry -> entry.getId().medicineId()).toList())
                .stream()
                .collect(Collectors.toMap(MedicineResponse::id, Function.identity()));
        List<AvailabilityItemResponse> content = result.stream()
                .map(entry -> toResponse(entry, medicines.get(entry.getId().medicineId())))
                .toList();
        return PageResponse.of(content, page, size, result.getTotalElements());
    }

    /** States the status of a medicine, listing it if the pharmacy did not list it yet. */
    @Transactional
    public AvailabilityItemResponse set(String subject, UUID medicineId, AvailabilityStatus status) {
        ManagedPharmacy mine = pharmacyService.requireOwnApproved(subject);
        if (!catalogService.isActive(medicineId)) {
            throw new NotFoundException("MEDICINE_NOT_FOUND", "Medicine not found.");
        }
        AvailabilityId id = new AvailabilityId(mine.pharmacyId(), medicineId);
        Instant now = clock.instant();
        Availability entry = repository.findById(id).orElseGet(() -> new Availability(id, status, now, mine.userId()));
        entry.confirm(status, now, mine.userId());
        return respond(repository.saveAndFlush(entry));
    }

    /** Says the stored status is still true, which restarts the freshness clock. */
    @Transactional
    public AvailabilityItemResponse confirm(String subject, UUID medicineId) {
        ManagedPharmacy mine = pharmacyService.requireOwnApproved(subject);
        Availability entry = find(mine, medicineId);
        entry.confirm(entry.getStatus(), clock.instant(), mine.userId());
        return respond(repository.saveAndFlush(entry));
    }

    /** Stops listing a medicine. The public then sees it as unknown for this pharmacy. */
    @Transactional
    public void remove(String subject, UUID medicineId) {
        ManagedPharmacy mine = pharmacyService.requireOwnApproved(subject);
        repository.delete(find(mine, medicineId));
    }

    private Availability find(ManagedPharmacy mine, UUID medicineId) {
        return repository.findById(new AvailabilityId(mine.pharmacyId(), medicineId))
                .orElseThrow(() -> new NotFoundException("AVAILABILITY_NOT_FOUND", "This pharmacy does not list that medicine."));
    }

    private AvailabilityItemResponse respond(Availability entry) {
        MedicineResponse medicine = catalogService.findMedicines(List.of(entry.getId().medicineId())).get(0);
        return toResponse(entry, medicine);
    }

    private AvailabilityItemResponse toResponse(Availability entry, MedicineResponse medicine) {
        PublicAvailabilityStatus publicStatus = AvailabilityFreshness.resolve(
                entry.getStatus(), entry.getLastConfirmedAt(), clock.instant(), properties.availabilityFreshness());
        return new AvailabilityItemResponse(
                medicine.id(),
                medicine.name(),
                medicine.genericName(),
                medicine.strength(),
                medicine.dosageForm(),
                medicine.active(),
                entry.getStatus(),
                publicStatus,
                entry.getLastConfirmedAt());
    }
}
