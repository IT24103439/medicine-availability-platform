package lk.medicineavailability.identity;

/** A local user as other modules see it. The subject is the token {@code sub}; no personal data is kept. */
public record UserAccount(Long id, String subject, Role role) {
}
