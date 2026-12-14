package lk.medicineavailability.platform;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import lk.medicineavailability.identity.IdentityService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

class AdministratorBootstrapTest {

    private final IdentityService identityService = mock(IdentityService.class);

    @Test
    void createsTheConfiguredAdministrator() throws Exception {
        new AdministratorBootstrap(identityService, "first-admin").run(new DefaultApplicationArguments());

        verify(identityService).ensureAdministrator("first-admin");
    }

    @Test
    void doesNothingWhenNoAdministratorIsConfigured() throws Exception {
        new AdministratorBootstrap(identityService, "").run(new DefaultApplicationArguments());
        new AdministratorBootstrap(identityService, (String) null).run(new DefaultApplicationArguments());

        verify(identityService, never()).ensureAdministrator(anyString());
    }
}
