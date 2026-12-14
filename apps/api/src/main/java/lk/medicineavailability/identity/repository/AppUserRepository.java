package lk.medicineavailability.identity.repository;

import java.util.Optional;
import lk.medicineavailability.identity.domain.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findBySubject(String subject);
}
