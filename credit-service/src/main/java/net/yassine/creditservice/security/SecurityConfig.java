package net.yassine.creditservice.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * OAuth 2.0 resource server: every API call must carry a Keycloak access token.
 * Rights are enforced here, on the server, whatever the front end shows.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> h.frameOptions(f -> f.sameOrigin()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**", "/actuator/info", "/h2-console/**",
                                "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        // MCP endpoint: only the chatbot's service account (client credentials) may call it
                        .requestMatchers("/mcp/**", "/mcp").hasRole("BOT")
                        .requestMatchers(HttpMethod.POST, "/api/credit-requests").hasRole("CLIENT")
                        .requestMatchers(HttpMethod.GET, "/api/credit-requests/mine").hasRole("CLIENT")
                        .requestMatchers("/api/telegram/**").hasRole("CLIENT")
                        .requestMatchers(HttpMethod.GET, "/api/credit-requests/stats").hasRole("CONSEILLER")
                        .requestMatchers(HttpMethod.PUT, "/api/credit-requests/*/decision").hasRole("CONSEILLER")
                        .requestMatchers(HttpMethod.GET, "/api/credit-requests").hasRole("CONSEILLER")
                        // single request: owner or advisor, checked in the service layer
                        .requestMatchers(HttpMethod.GET, "/api/credit-requests/*").hasAnyRole("CLIENT", "CONSEILLER")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(o -> o.jwt(jwt -> jwt.jwtAuthenticationConverter(new KeycloakJwtConverter())))
                .build();
    }

    /** Maps Keycloak realm roles (realm_access.roles) to Spring authorities ROLE_xxx. */
    static class KeycloakJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {
        @Override
        public AbstractAuthenticationToken convert(Jwt jwt) {
            Collection<GrantedAuthority> authorities = realmRoles(jwt).stream()
                    .map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r))
                    .toList();
            String name = jwt.getClaimAsString("preferred_username");
            return new JwtAuthenticationToken(jwt, authorities, name != null ? name : jwt.getSubject());
        }

        @SuppressWarnings("unchecked")
        private static List<String> realmRoles(Jwt jwt) {
            Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
            if (realmAccess == null || !(realmAccess.get("roles") instanceof List<?> roles)) return List.of();
            return (List<String>) roles;
        }
    }
}
