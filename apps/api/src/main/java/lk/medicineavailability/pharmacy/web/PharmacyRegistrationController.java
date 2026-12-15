package lk.medicineavailability.pharmacy.web;

import jakarta.validation.Valid;
import java.net.URI;
import java.security.Principal;
import lk.medicineavailability.pharmacy.MyPharmacyResponse;
import lk.medicineavailability.pharmacy.PharmacyRegistrationRequest;
import lk.medicineavailability.pharmacy.PharmacyService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Both operations need a valid token; the principal name is the token subject. */
@RestController
class PharmacyRegistrationController {

    private final PharmacyService pharmacyService;

    PharmacyRegistrationController(PharmacyService pharmacyService) {
        this.pharmacyService = pharmacyService;
    }

    @PostMapping("/api/v1/pharmacies")
    ResponseEntity<MyPharmacyResponse> register(
            @Valid @RequestBody PharmacyRegistrationRequest request, Principal principal) {
        MyPharmacyResponse response = pharmacyService.register(principal.getName(), request);
        return ResponseEntity.created(URI.create("/api/v1/me/pharmacy")).body(response);
    }

    @PutMapping("/api/v1/me/pharmacy")
    MyPharmacyResponse update(@Valid @RequestBody PharmacyRegistrationRequest request, Principal principal) {
        return pharmacyService.updateOwn(principal.getName(), request);
    }

    @GetMapping("/api/v1/me/pharmacy")
    MyPharmacyResponse mine(Principal principal) {
        return pharmacyService.findOwn(principal.getName());
    }
}
