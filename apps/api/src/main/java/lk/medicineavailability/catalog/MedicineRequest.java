package lk.medicineavailability.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** What an administrator sends to add or change a catalogue entry. The service trims the text. */
public record MedicineRequest(
        @NotNull @NotBlank @Size(max = 150) String name,
        @Size(max = 150) String genericName,
        @Size(max = 50) String strength,
        @Size(max = 50) String dosageForm) {
}
