package lk.medicineavailability.pharmacy.repository;

import java.util.UUID;
import lk.medicineavailability.pharmacy.domain.Pharmacy;
import lk.medicineavailability.pharmacy.domain.PharmacyStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PharmacyRepository extends JpaRepository<Pharmacy, UUID> {

    boolean existsByIdAndStatus(UUID id, PharmacyStatus status);
}
