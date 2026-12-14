package lk.medicineavailability.search.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import lk.medicineavailability.platform.PageResponse;
import lk.medicineavailability.search.PharmacyAvailabilityResponse;
import lk.medicineavailability.search.PharmacyDetailsResponse;
import lk.medicineavailability.search.PharmacyViewService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/pharmacies/{pharmacyId}")
class PharmacyController {

    private final PharmacyViewService pharmacyViewService;

    PharmacyController(PharmacyViewService pharmacyViewService) {
        this.pharmacyViewService = pharmacyViewService;
    }

    @GetMapping
    PharmacyDetailsResponse details(@PathVariable UUID pharmacyId) {
        return pharmacyViewService.getPharmacy(pharmacyId);
    }

    @GetMapping("/availability")
    PageResponse<PharmacyAvailabilityResponse> availability(
            @PathVariable UUID pharmacyId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return pharmacyViewService.listAvailability(pharmacyId, page, size);
    }
}
