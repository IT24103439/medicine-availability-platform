package lk.medicineavailability.identity;

import java.util.Optional;
import lk.medicineavailability.identity.domain.AppUser;
import lk.medicineavailability.identity.repository.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Maps a token subject to a local user and role. Roles are stored here, not read from tokens (ADR 0005). */
@Service
public class IdentityService {

    private final AppUserRepository users;

    public IdentityService(AppUserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public Optional<UserAccount> findBySubject(String subject) {
        return users.findBySubject(subject).map(IdentityService::toAccount);
    }

    /** Returns the user for this subject, creating it as pharmacy staff on first registration. */
    @Transactional
    public UserAccount registerStaff(String subject) {
        return toAccount(users.findBySubject(subject)
                .orElseGet(() -> users.save(new AppUser(subject, Role.PHARMACY_STAFF))));
    }

    /** Makes sure the given subject exists as an administrator. Safe to run on every start. */
    @Transactional
    public void ensureAdministrator(String subject) {
        users.findBySubject(subject).ifPresentOrElse(
                AppUser::makeAdministrator,
                () -> users.save(new AppUser(subject, Role.ADMIN)));
    }

    private static UserAccount toAccount(AppUser user) {
        return new UserAccount(user.getId(), user.getSubject(), user.getRole());
    }
}
