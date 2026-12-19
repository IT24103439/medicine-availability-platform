package lk.medicineavailability.location;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The new name for an existing locality. A locality never moves to another district. */
public record LocalityRenameRequest(@NotNull @NotBlank @Size(max = 100) String name) {
}
