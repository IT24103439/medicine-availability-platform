package lk.medicineavailability.pharmacy;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The reason is shown to the person who registered, so it is required. The service trims it. */
public record RejectionRequest(
        @NotNull @Size(max = 500) @Pattern(regexp = "(?s)\\s*\\S.+\\S\\s*", message = "must be at least 3 characters")
                String reason) {
}
