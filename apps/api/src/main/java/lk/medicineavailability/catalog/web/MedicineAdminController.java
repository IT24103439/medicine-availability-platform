package lk.medicineavailability.catalog.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.security.Principal;
import java.util.UUID;
import lk.medicineavailability.catalog.MedicineAdminService;
import lk.medicineavailability.catalog.MedicineRequest;
import lk.medicineavailability.catalog.MedicineResponse;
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
@RequestMapping("/api/v1/admin/medicines")
class MedicineAdminController {

    private final MedicineAdminService service;

    MedicineAdminController(MedicineAdminService service) {
        this.service = service;
    }

    @GetMapping
    PageResponse<MedicineResponse> list(
            @RequestParam(required = false) @Size(max = 100) String query,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size,
            Principal principal) {
        return service.list(principal.getName(), query, active, page, size);
    }

    @PostMapping
    ResponseEntity<MedicineResponse> create(@Valid @RequestBody MedicineRequest request, Principal principal) {
        MedicineResponse created = service.create(principal.getName(), request);
        return ResponseEntity.created(URI.create("/api/v1/admin/medicines/" + created.id())).body(created);
    }

    @PutMapping("/{medicineId}")
    MedicineResponse update(
            @PathVariable UUID medicineId, @Valid @RequestBody MedicineRequest request, Principal principal) {
        return service.update(principal.getName(), medicineId, request);
    }

    @PostMapping("/{medicineId}/deactivate")
    MedicineResponse deactivate(@PathVariable UUID medicineId, Principal principal) {
        return service.deactivate(principal.getName(), medicineId);
    }

    @PostMapping("/{medicineId}/activate")
    MedicineResponse activate(@PathVariable UUID medicineId, Principal principal) {
        return service.activate(principal.getName(), medicineId);
    }
}
