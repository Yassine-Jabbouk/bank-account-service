package net.yassine.creditservice.security;

import org.springframework.security.oauth2.jwt.Jwt;

/** Verified identity of an E-Bank client, as asserted by Keycloak. */
public record ClientIdentity(String clientId, String username, String fullName) {
    public static ClientIdentity fromJwt(Jwt jwt) {
        String username = jwt.getClaimAsString("preferred_username");
        String name = jwt.getClaimAsString("name");
        return new ClientIdentity(jwt.getSubject(), username, name != null ? name : username);
    }
}
