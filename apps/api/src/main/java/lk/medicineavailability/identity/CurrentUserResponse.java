package lk.medicineavailability.identity;

/** Who is signed in. The role is null for a person who has not registered yet. Used only to choose which links to show. */
public record CurrentUserResponse(Role role) {
}
