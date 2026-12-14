package lk.medicineavailability.location.repository;

import lk.medicineavailability.location.domain.Locality;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LocalityRepository extends JpaRepository<Locality, Long> {
}
