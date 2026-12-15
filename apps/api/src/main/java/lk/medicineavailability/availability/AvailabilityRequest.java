package lk.medicineavailability.availability;

import jakarta.validation.constraints.NotNull;

/** The status a pharmacy states for one medicine. {@code UNKNOWN} is never stated; it is derived. */
public record AvailabilityRequest(@NotNull AvailabilityStatus status) {
}
