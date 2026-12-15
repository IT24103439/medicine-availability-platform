package lk.medicineavailability.identity.web;

import java.security.Principal;
import lk.medicineavailability.identity.CurrentUserResponse;
import lk.medicineavailability.identity.IdentityService;
import lk.medicineavailability.identity.UserAccount;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CurrentUserController {

    private final IdentityService identityService;

    CurrentUserController(IdentityService identityService) {
        this.identityService = identityService;
    }

    @GetMapping("/api/v1/me")
    CurrentUserResponse me(Principal principal) {
        return new CurrentUserResponse(
                identityService.findBySubject(principal.getName()).map(UserAccount::role).orElse(null));
    }
}
