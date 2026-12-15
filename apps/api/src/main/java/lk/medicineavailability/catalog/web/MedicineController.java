package lk.medicineavailability.catalog.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import lk.medicineavailability.catalog.CatalogService;
import lk.medicineavailability.catalog.MedicineResponse;
import lk.medicineavailability.platform.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The catalogue as pharmacy staff see it when choosing medicines. The service checks the role. */
@RestController
@RequestMapping("/api/v1/medicines")
class MedicineController {

    private final CatalogService catalogService;

    MedicineController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    PageResponse<MedicineResponse> list(
            @RequestParam(required = false) @Size(max = 100) String query,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size,
            Principal principal) {
        return catalogService.listActive(principal.getName(), query, page, size);
    }
}
