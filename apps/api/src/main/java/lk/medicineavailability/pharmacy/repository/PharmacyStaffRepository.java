package lk.medicineavailability.pharmacy.repository;

import lk.medicineavailability.pharmacy.domain.PharmacyStaff;
import org.springframework.data.jpa.repository.JpaRepository;

/** The key is the user id, so {@code findById} finds the one pharmacy a user manages. */
public interface PharmacyStaffRepository extends JpaRepository<PharmacyStaff, Long> {
}
