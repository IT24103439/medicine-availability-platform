package lk.medicineavailability.platform;

import lk.medicineavailability.identity.IdentityService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Creates the first administrator from configuration at startup (ADR 0005). Nothing is hard-coded. */
@Component
class AdministratorBootstrap implements ApplicationRunner {

    private final IdentityService identityService;
    private final String subject;

    @Autowired
    AdministratorBootstrap(IdentityService identityService, AppProperties properties) {
        this(identityService, properties.security().firstAdministratorSubject());
    }

    AdministratorBootstrap(IdentityService identityService, String subject) {
        this.identityService = identityService;
        this.subject = subject;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        if (subject != null && !subject.isBlank()) {
            identityService.ensureAdministrator(subject);
        }
    }
}
