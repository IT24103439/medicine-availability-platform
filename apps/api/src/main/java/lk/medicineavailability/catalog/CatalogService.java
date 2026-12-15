package lk.medicineavailability.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lk.medicineavailability.catalog.domain.Medicine;
import lk.medicineavailability.catalog.repository.MedicineRepository;
import lk.medicineavailability.identity.IdentityService;
import lk.medicineavailability.identity.Role;
import lk.medicineavailability.platform.ForbiddenException;
import lk.medicineavailability.platform.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What other modules, and pharmacy staff choosing medicines, may ask the catalogue module. */
@Service
public class CatalogService {

    private static final Sort NAME_ORDER = Sort.by(Sort.Order.asc("name").ignoreCase(), Sort.Order.asc("id"));
    private static final String ESCAPE = "\\";

    private final MedicineRepository repository;
    private final IdentityService identityService;

    public CatalogService(MedicineRepository repository, IdentityService identityService) {
        this.repository = repository;
        this.identityService = identityService;
    }

    /** True only for a medicine that exists and has not been removed from the catalogue. */
    @Transactional(readOnly = true)
    public boolean isActive(UUID medicineId) {
        return repository.existsByIdAndActiveTrue(medicineId);
    }

    /** The given medicines, active or not, because an existing listing can outlive its catalogue entry. */
    @Transactional(readOnly = true)
    public List<MedicineResponse> findMedicines(Collection<UUID> medicineIds) {
        return repository.findAllById(medicineIds).stream().map(CatalogService::toResponse).toList();
    }

    /** The active medicines a pharmacy can choose from. {@code query} matches part of the name or generic name. */
    @Transactional(readOnly = true)
    public PageResponse<MedicineResponse> listActive(String subject, String query, int page, int size) {
        boolean isStaff = identityService.findBySubject(subject).filter(user -> user.role() == Role.PHARMACY_STAFF).isPresent();
        if (!isStaff) {
            throw new ForbiddenException("FORBIDDEN", "Only pharmacy staff can do this.");
        }
        Page<Medicine> result = repository.search(likePattern(query), List.of(true), PageRequest.of(page, size, NAME_ORDER));
        return PageResponse.of(result.stream().map(CatalogService::toResponse).toList(), page, size, result.getTotalElements());
    }

    /** A lower-case LIKE pattern for part of a name; wildcard characters in the text match themselves. */
    static String likePattern(String query) {
        String term = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String escaped = term.replace(ESCAPE, ESCAPE + ESCAPE).replace("%", ESCAPE + "%").replace("_", ESCAPE + "_");
        return "%" + escaped + "%";
    }

    static MedicineResponse toResponse(Medicine medicine) {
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
