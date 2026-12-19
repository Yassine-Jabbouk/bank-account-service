package net.yassine.ebankbot.credit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Map;

/**
 * Gets an OAuth 2.0 access token for the chatbot's own Keycloak service account (client credentials grant).
 * The credit service only accepts MCP calls carrying a token with the BOT role.
 */
@Component
public class KeycloakTokenProvider {
    private final RestClient restClient = RestClient.create();
    private final String tokenUrl;
    private final String clientId;
    private final String clientSecret;
    private String token;
    private Instant expiresAt = Instant.EPOCH;

    public KeycloakTokenProvider(@Value("${ebank.keycloak.token-url}") String tokenUrl,
                                 @Value("${ebank.keycloak.client-id}") String clientId,
                                 @Value("${ebank.keycloak.client-secret}") String clientSecret) {
        this.tokenUrl = tokenUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    @SuppressWarnings("unchecked")
    public synchronized String accessToken() {
        if (token != null && Instant.now().isBefore(expiresAt.minusSeconds(30))) return token;
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        Map<String, Object> response = restClient.post().uri(tokenUrl)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);
        token = (String) response.get("access_token");
        expiresAt = Instant.now().plusSeconds(((Number) response.get("expires_in")).longValue());
        return token;
    }
}
