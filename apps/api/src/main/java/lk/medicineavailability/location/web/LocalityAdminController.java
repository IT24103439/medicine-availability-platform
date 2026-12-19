package lk.medicineavailability.location.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.security.Principal;
import lk.medicineavailability.location.LocalityAdminService;
import lk.medicineavailability.location.LocalityRenameRequest;
import lk.medicineavailability.location.LocalityRequest;
import lk.medicineavailability.location.LocalityResponse;
import lk.medicineavailability.platform.PageResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Administrator endpoints. The service checks the role; the principal name is the token subject. */
@RestController
@RequestMapping("/api/v1/admin/localities")
class LocalityAdminController {

    private final LocalityAdminService service;

    LocalityAdminController(LocalityAdminService service) {
        this.service = service;
    }

    @GetMapping
    PageResponse<LocalityResponse> list(
            @RequestParam(required = false) @Size(max = 50) String district,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size,
            Principal principal) {
        return service.list(principal.getName(), district, page, size);
    }

    @PostMapping
    ResponseEntity<LocalityResponse> create(@Valid @RequestBody LocalityRequest request, Principal principal) {
        LocalityResponse created = service.create(principal.getName(), request);
        return ResponseEntity.created(URI.create("/api/v1/admin/localities/" + created.id())).body(created);
    }

    @PutMapping("/{localityId}")
    LocalityResponse rename(
            @PathVariable Long localityId, @Valid @RequestBody LocalityRenameRequest request, Principal principal) {
        return service.rename(principal.getName(), localityId, request);
    }
}
