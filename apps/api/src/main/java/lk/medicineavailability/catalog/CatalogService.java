package lk.medicineavailability.catalog;

import java.util.UUID;
import lk.medicineavailability.catalog.repository.MedicineRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What other modules may ask the catalogue module. */
@Service
public class CatalogService {

    private final MedicineRepository repository;

    public CatalogService(MedicineRepository repository) {
        this.repository = repository;
    }

    /** True only for a medicine that exists and has not been removed from the catalogue. */
    @Transactional(readOnly = true)
    public boolean isActive(UUID medicineId) {
        return repository.existsByIdAndActiveTrue(medicineId);
    }
}
