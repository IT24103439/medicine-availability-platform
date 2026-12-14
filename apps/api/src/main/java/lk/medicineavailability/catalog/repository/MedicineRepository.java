package lk.medicineavailability.catalog.repository;

import java.util.UUID;
import lk.medicineavailability.catalog.domain.Medicine;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicineRepository extends JpaRepository<Medicine, UUID> {

    boolean existsByIdAndActiveTrue(UUID id);
}
