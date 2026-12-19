package net.yassine.ebankbot.credit;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * MCP client of the credit service. Every call carries the chatbot's Keycloak token.
 * The Telegram chat id passed to the tools always comes from the Telegram update handled by our code,
 * never from the LLM, so the model cannot act on behalf of another client.
 */
@Component
public class CreditMcpClient {
    private static final Logger log = LoggerFactory.getLogger(CreditMcpClient.class);
    private final String baseUrl;
    private final KeycloakTokenProvider tokens;
    private final JsonMapper json = JsonMapper.builder()
            .disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private McpSyncClient client;

    public CreditMcpClient(@Value("${ebank.credit.mcp-url}") String baseUrl, KeycloakTokenProvider tokens) {
        this.baseUrl = baseUrl;
        this.tokens = tokens;
    }

    public record LinkResult(boolean linked, String clientName, String message) {}
    public record ValidationResult(boolean valid, String message) {}
    public record SubmitResult(boolean success, String reference, String status, String message) {}
    public record CreditRequestView(String reference, double amount, int durationMonths, String status,
                                    String channel, String createdAt, String decisionReason) {}
    public record MyRequestsResult(boolean success, String message, List<CreditRequestView> requests) {}

    public LinkResult linkTelegramAccount(String code, long chatId) {
        return call("linkTelegramAccount", Map.of("linkCode", code, "telegramChatId", chatId), LinkResult.class);
    }

    public LinkResult getLinkedClient(long chatId) {
        return call("getLinkedClient", Map.of("telegramChatId", chatId), LinkResult.class);
    }

    public ValidationResult validateCreditRequest(double amount, int durationMonths) {
        return call("validateCreditRequest", Map.of("amount", amount, "durationMonths", durationMonths),
                ValidationResult.class);
    }

    public SubmitResult submitCreditRequest(long chatId, double amount, int durationMonths) {
        return call("submitCreditRequest",
                Map.of("telegramChatId", chatId, "amount", amount, "durationMonths", durationMonths), SubmitResult.class);
    }

    public MyRequestsResult listMyCreditRequests(long chatId) {
        return call("listMyCreditRequests", Map.of("telegramChatId", chatId), MyRequestsResult.class);
    }

    private <T> T call(String tool, Map<String, Object> args, Class<T> type) {
        long start = System.currentTimeMillis();
        try {
            McpSchema.CallToolResult result = client().callTool(new McpSchema.CallToolRequest(tool, args));
            String text = result.content().stream()
                    .filter(c -> c instanceof McpSchema.TextContent)
                    .map(c -> ((McpSchema.TextContent) c).text())
                    .collect(Collectors.joining());
            if (Boolean.TRUE.equals(result.isError())) {
                throw new IllegalStateException("MCP tool " + tool + " failed: " + text);
            }
            log.info("MCP call {} -> credit-service OK in {} ms", tool, System.currentTimeMillis() - start);
            return json.readValue(text, type);
        } catch (Exception e) {
            log.error("MCP call {} -> credit-service FAILED after {} ms: {}", tool, System.currentTimeMillis() - start, e.toString());
            reset();
            throw new CreditServiceUnavailableException("Le service crédit est momentanément indisponible.", e);
        }
    }

    private synchronized McpSyncClient client() {
        if (client == null) {
            var transport = HttpClientStreamableHttpTransport.builder(baseUrl)
                    .endpoint("/mcp")
                    .connectTimeout(Duration.ofSeconds(5))
                    .httpRequestCustomizer((builder, method, uri, body, context) ->
                            builder.header("Authorization", "Bearer " + tokens.accessToken()))
                    .build();
            McpSyncClient c = McpClient.sync(transport)
                    .clientInfo(new McpSchema.Implementation("ebank-bot", "1.0.0"))
                    .requestTimeout(Duration.ofSeconds(15))
                    .build();
            c.initialize();
            client = c;
        }
        return client;
    }

    private synchronized void reset() {
        if (client != null) {
            try {
                client.close();
            } catch (Exception ignored) {
                // already broken
            }
            client = null;
        }
    }

    @PreDestroy
    void close() {
        reset();
    }
}
