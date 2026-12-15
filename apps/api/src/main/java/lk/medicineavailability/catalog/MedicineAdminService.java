package lk.medicineavailability.catalog;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lk.medicineavailability.catalog.domain.Medicine;
import lk.medicineavailability.catalog.repository.MedicineRepository;
import lk.medicineavailability.identity.IdentityService;
import lk.medicineavailability.identity.Role;
import lk.medicineavailability.platform.ConflictException;
import lk.medicineavailability.platform.ForbiddenException;
import lk.medicineavailability.platform.NotFoundException;
import lk.medicineavailability.platform.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrators maintain the catalogue. The role is checked here, from the database, on every call.
 * Entries are deactivated rather than deleted, because pharmacies' listings and reports refer to them.
 */
@Service
public class MedicineAdminService {

    private static final Sort NAME_ORDER = Sort.by(Sort.Order.asc("name").ignoreCase(), Sort.Order.asc("id"));
    private static final String ESCAPE = "\\";

    private final MedicineRepository repository;
    private final IdentityService identityService;

    public MedicineAdminService(MedicineRepository repository, IdentityService identityService) {
        this.repository = repository;
        this.identityService = identityService;
    }

    /** {@code active} null means both; {@code query} matches part of the name or the generic name. */
    @Transactional(readOnly = true)
    public PageResponse<MedicineResponse> list(String subject, String query, Boolean active, int page, int size) {
        requireAdmin(subject);
        List<Boolean> states = active == null ? List.of(true, false) : List.of(active);
        Page<Medicine> result = repository.search(likePattern(query), states, PageRequest.of(page, size, NAME_ORDER));
        return PageResponse.of(
                result.stream().map(MedicineAdminService::toResponse).toList(), page, size, result.getTotalElements());
    }

    @Transactional
    public MedicineResponse create(String subject, MedicineRequest request) {
        requireAdmin(subject);
        Medicine medicine = new Medicine(
                request.name().trim(),
                blankToNull(request.genericName()),
                blankToNull(request.strength()),
                blankToNull(request.dosageForm()));
        requireUniqueIdentity(medicine.getName(), medicine.getStrength(), medicine.getDosageForm(), null);
        return toResponse(repository.saveAndFlush(medicine));
    }

    @Transactional
    public MedicineResponse update(String subject, UUID medicineId, MedicineRequest request) {
        requireAdmin(subject);
        Medicine medicine = find(medicineId);
        String name = request.name().trim();
        String strength = blankToNull(request.strength());
        String dosageForm = blankToNull(request.dosageForm());
        // Checked before the entity changes: the query would otherwise flush the change and hit the index first.
        requireUniqueIdentity(name, strength, dosageForm, medicineId);
        medicine.change(name, blankToNull(request.genericName()), strength, dosageForm);
        return toResponse(repository.saveAndFlush(medicine));
    }

    @Transactional
    public MedicineResponse deactivate(String subject, UUID medicineId) {
        return setActive(subject, medicineId, false);
    }

    @Transactional
    public MedicineResponse activate(String subject, UUID medicineId) {
        return setActive(subject, medicineId, true);
    }

    private MedicineResponse setActive(String subject, UUID medicineId, boolean active) {
        requireAdmin(subject);
        Medicine medicine = find(medicineId);
        medicine.setActive(active);
        return toResponse(repository.saveAndFlush(medicine));
    }

    private Medicine find(UUID medicineId) {
        return repository.findById(medicineId)
                .orElseThrow(() -> new NotFoundException("MEDICINE_NOT_FOUND", "Medicine not found."));
    }

    /** The database index is the final guard; this check gives a clear error before it is reached. */
    private void requireUniqueIdentity(String name, String strength, String dosageForm, UUID ownId) {
        repository
                .findIdByIdentity(lower(name), lower(strength), lower(dosageForm))
                .filter(foundId -> !foundId.equals(ownId))
                .ifPresent(foundId -> {
                    throw new ConflictException(
                            "MEDICINE_ALREADY_EXISTS",
                            "The catalogue already has this medicine with the same strength and form.");
                });
    }

    private void requireAdmin(String subject) {
        identityService.findBySubject(subject)
                .filter(user -> user.role() == Role.ADMIN)
                .orElseThrow(() -> new ForbiddenException("FORBIDDEN", "Only administrators can do this."));
    }

    private static String likePattern(String query) {
        String term = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String escaped = term.replace(ESCAPE, ESCAPE + ESCAPE).replace("%", ESCAPE + "%").replace("_", ESCAPE + "_");
        return "%" + escaped + "%";
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static MedicineResponse toResponse(Medicine medicine) {
        return new MedicineResponse(
                medicine.getId(),
                medicine.getName(),
                medicine.getGenericName(),
                medicine.getStrength(),
                medicine.getDosageForm(),
                medicine.isActive(),
                medicine.getCreatedAt());
    }
}
