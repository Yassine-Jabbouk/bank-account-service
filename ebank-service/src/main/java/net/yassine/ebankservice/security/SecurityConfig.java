package net.yassine.ebankservice.security;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;
import java.util.Map;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> h.frameOptions(f -> f.sameOrigin()))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        .requestMatchers("/actuator/**", "/h2-console/**", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        // MCP endpoint used by the existing web chatbot (read-only account tools), unchanged
                        .requestMatchers("/mcp", "/mcp/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/accounts/*/operations", "/operations/simulate").hasRole("CONSEILLER")
                        .requestMatchers(HttpMethod.GET, "/accounts/**").hasAnyRole("CLIENT", "CONSEILLER")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(jwt -> jwt.jwtAuthenticationConverter(token -> {
                    Map<String, Object> realmAccess = token.getClaimAsMap("realm_access");
                    List<GrantedAuthority> authorities = realmAccess != null && realmAccess.get("roles") instanceof List<?> roles
                            ? roles.stream().map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r)).toList()
                            : List.of();
                    return new JwtAuthenticationToken(token, authorities, token.getClaimAsString("preferred_username"));
                })))
                .build();
    }
}
