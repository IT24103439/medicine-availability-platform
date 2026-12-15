package lk.medicineavailability.availability.repository;

import java.util.UUID;
import lk.medicineavailability.availability.domain.Availability;
import lk.medicineavailability.availability.domain.AvailabilityId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AvailabilityRepository extends JpaRepository<Availability, AvailabilityId> {

    Page<Availability> findByIdPharmacyId(UUID pharmacyId, Pageable pageable);
}
