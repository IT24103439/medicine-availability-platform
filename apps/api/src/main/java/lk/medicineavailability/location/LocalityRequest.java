package lk.medicineavailability.location;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** What an administrator sends to add a locality. The service trims the text. */
public record LocalityRequest(
        @NotNull @NotBlank @Size(max = 50) String districtName,
        @NotNull @NotBlank @Size(max = 100) String name) {
}
