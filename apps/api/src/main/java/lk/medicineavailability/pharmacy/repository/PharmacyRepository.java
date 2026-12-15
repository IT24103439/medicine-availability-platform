package lk.medicineavailability.pharmacy.repository;

import java.util.UUID;
import lk.medicineavailability.pharmacy.domain.Pharmacy;
import lk.medicineavailability.pharmacy.PharmacyStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PharmacyRepository extends JpaRepository<Pharmacy, UUID> {

    boolean existsByIdAndStatus(UUID id, PharmacyStatus status);

    Page<Pharmacy> findByStatus(PharmacyStatus status, Pageable pageable);
}
