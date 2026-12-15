package lk.medicineavailability.availability.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.security.Principal;
import java.util.UUID;
import lk.medicineavailability.availability.AvailabilityItemResponse;
import lk.medicineavailability.availability.AvailabilityRequest;
import lk.medicineavailability.availability.AvailabilityService;
import lk.medicineavailability.platform.PageResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Availability of the signed-in staff member's own pharmacy. No request names a pharmacy. */
@RestController
@RequestMapping("/api/v1/me/pharmacy/availability")
class AvailabilityController {

    private final AvailabilityService service;

    AvailabilityController(AvailabilityService service) {
        this.service = service;
    }

    @GetMapping
    PageResponse<AvailabilityItemResponse> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size,
            Principal principal) {
        return service.list(principal.getName(), page, size);
    }

    @PutMapping("/{medicineId}")
    AvailabilityItemResponse set(
            @PathVariable UUID medicineId, @Valid @RequestBody AvailabilityRequest request, Principal principal) {
        return service.set(principal.getName(), medicineId, request.status());
    }

    @PostMapping("/{medicineId}/confirm")
    AvailabilityItemResponse confirm(@PathVariable UUID medicineId, Principal principal) {
        return service.confirm(principal.getName(), medicineId);
    }

    @DeleteMapping("/{medicineId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable UUID medicineId, Principal principal) {
        service.remove(principal.getName(), medicineId);
    }
}
