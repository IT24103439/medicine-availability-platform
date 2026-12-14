package lk.medicineavailability.pharmacy;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * The details a person enters to register their pharmacy. Status and owner are never accepted
 * from the client. The text patterns require at least two visible characters; the service trims.
 */
public record PharmacyRegistrationRequest(
        @NotNull @Size(max = 150) @Pattern(regexp = "(?s)\\s*\\S.*\\S\\s*", message = "must be at least 2 characters")
                String name,
        @NotNull @Positive Long localityId,
        @NotNull @Size(max = 255) @Pattern(regexp = "(?s)\\s*\\S.*\\S\\s*", message = "must be at least 2 characters")
                String address,
        @Size(max = 30) @Pattern(
                        regexp = "\\s*|\\s*\\+?[0-9 ]{9,19}\\s*",
                        message = "must be a phone number of 9 to 19 digits, optionally starting with +")
                String phone) {
}
