package lk.medicineavailability.identity;

import java.util.List;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Turns a validated token into an authentication. The token only proves who the caller is: the
 * authorities come from the local user table, and role, group and scope claims are ignored.
 */
@Component
public class IdentityAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final IdentityService identityService;

    public IdentityAuthenticationConverter(IdentityService identityService) {
        this.identityService = identityService;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        String subject = jwt.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new InvalidBearerTokenException("The token has no subject.");
        }
        List<GrantedAuthority> authorities = identityService.findBySubject(subject)
                .<GrantedAuthority>map(user -> new SimpleGrantedAuthority("ROLE_" + user.role().name()))
                .stream()
                .toList();
        return new JwtAuthenticationToken(jwt, authorities, subject);
    }
}
