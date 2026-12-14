package lk.medicineavailability.location.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.medicineavailability.location.LocalityResponse;
import lk.medicineavailability.location.LocationService;
import lk.medicineavailability.platform.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/localities")
class LocalityController {

    private final LocationService locationService;

    LocalityController(LocationService locationService) {
        this.locationService = locationService;
    }

    @GetMapping
    PageResponse<LocalityResponse> list(
            @RequestParam @Size(max = 50) @Pattern(regexp = "(?s)\\s*\\S.*", message = "must not be blank") String district,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size) {
        return locationService.listLocalities(district, page, size);
    }
}
