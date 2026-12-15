package lk.medicineavailability.pharmacy.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.security.Principal;
import java.util.UUID;
import lk.medicineavailability.pharmacy.AdminPharmacyResponse;
import lk.medicineavailability.pharmacy.PharmacyReviewService;
import lk.medicineavailability.pharmacy.PharmacyStatus;
import lk.medicineavailability.pharmacy.RejectionRequest;
import lk.medicineavailability.platform.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Administrator endpoints. The service checks the role; the principal name is the token subject. */
@RestController
@RequestMapping("/api/v1/admin/pharmacies")
class PharmacyReviewController {

    private final PharmacyReviewService reviewService;

    PharmacyReviewController(PharmacyReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping
    PageResponse<AdminPharmacyResponse> list(
            @RequestParam(required = false) PharmacyStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size,
            Principal principal) {
        return reviewService.list(principal.getName(), status, page, size);
    }

    @PostMapping("/{pharmacyId}/approve")
    AdminPharmacyResponse approve(@PathVariable UUID pharmacyId, Principal principal) {
        return reviewService.approve(principal.getName(), pharmacyId);
    }

    @PostMapping("/{pharmacyId}/reject")
    AdminPharmacyResponse reject(
            @PathVariable UUID pharmacyId, @Valid @RequestBody RejectionRequest request, Principal principal) {
        return reviewService.reject(principal.getName(), pharmacyId, request.reason());
    }

    @PostMapping("/{pharmacyId}/suspend")
    AdminPharmacyResponse suspend(@PathVariable UUID pharmacyId, Principal principal) {
        return reviewService.suspend(principal.getName(), pharmacyId);
    }
}
