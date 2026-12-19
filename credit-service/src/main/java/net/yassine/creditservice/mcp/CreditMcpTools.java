package net.yassine.creditservice.mcp;

import lombok.extern.slf4j.Slf4j;
import net.yassine.creditservice.dto.CreditRequestDTO;
import net.yassine.creditservice.entities.Channel;
import net.yassine.creditservice.security.ClientIdentity;
import net.yassine.creditservice.services.BusinessException;
import net.yassine.creditservice.services.CreditRequestService;
import net.yassine.creditservice.services.TelegramLinkService;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * MCP tools used by the chatbot. The /mcp endpoint is restricted to the chatbot's Keycloak service account
 * (role BOT). The telegramChatId is set by the chatbot code from the Telegram update, never by the LLM,
 * and is resolved here to the client identity verified at link time.
 */
@Component
@Slf4j
public class CreditMcpTools {
    private final CreditRequestService creditService;
    private final TelegramLinkService linkService;

    public CreditMcpTools(CreditRequestService creditService, TelegramLinkService linkService) {
        this.creditService = creditService;
        this.linkService = linkService;
    }

    public record LinkResult(boolean linked, String clientName, String message) {}
    public record ValidationResult(boolean valid, String message) {}
    public record SubmitResult(boolean success, String reference, String status, String message) {}
    public record MyRequestsResult(boolean success, String message, List<CreditRequestDTO> requests) {}

    @McpTool(name = "linkTelegramAccount",
            description = "Associe un chat Telegram au client E-Bank qui a généré le code de liaison dans l'application web")
    public LinkResult linkTelegramAccount(
            @McpToolParam(description = "Code de liaison à usage unique généré dans l'application web") String linkCode,
            @McpToolParam(description = "Identifiant du chat Telegram") Long telegramChatId) {
        try {
            ClientIdentity client = linkService.link(linkCode, telegramChatId);
            return new LinkResult(true, client.fullName(), "Compte Telegram associé à " + client.fullName() + ".");
        } catch (BusinessException e) {
            return new LinkResult(false, null, e.getMessage());
        }
    }

    @McpTool(name = "getLinkedClient", description = "Indique à quel client E-Bank un chat Telegram est associé")
    public LinkResult getLinkedClient(@McpToolParam(description = "Identifiant du chat Telegram") Long telegramChatId) {
        return linkService.resolve(telegramChatId)
                .map(c -> new LinkResult(true, c.fullName(), "Chat associé à " + c.fullName() + "."))
                .orElse(new LinkResult(false, null, "Ce chat Telegram n'est associé à aucun client E-Bank."));
    }

    @McpTool(name = "validateCreditRequest",
            description = "Vérifie qu'un montant et une durée respectent les règles de crédit, sans rien enregistrer")
    public ValidationResult validateCreditRequest(
            @McpToolParam(description = "Montant demandé en MAD") Double amount,
            @McpToolParam(description = "Durée du crédit en mois") Integer durationMonths) {
        try {
            creditService.validate(amount == null ? null : BigDecimal.valueOf(amount), durationMonths);
            return new ValidationResult(true, "Demande valide.");
        } catch (BusinessException e) {
            return new ValidationResult(false, e.getMessage());
        }
    }

    @McpTool(name = "submitCreditRequest",
            description = "Enregistre une demande de crédit pour le client associé au chat Telegram, après confirmation explicite du client")
    public SubmitResult submitCreditRequest(
            @McpToolParam(description = "Identifiant du chat Telegram") Long telegramChatId,
            @McpToolParam(description = "Montant demandé en MAD") Double amount,
            @McpToolParam(description = "Durée du crédit en mois") Integer durationMonths) {
        try {
            ClientIdentity client = linkService.require(telegramChatId);
            CreditRequestDTO created = creditService.submit(client,
                    amount == null ? null : BigDecimal.valueOf(amount), durationMonths, Channel.TELEGRAM);
            return new SubmitResult(true, created.reference(), created.status().name(), "Demande enregistrée.");
        } catch (BusinessException e) {
            log.info("Telegram credit request refused for chat {}: {}", telegramChatId, e.getMessage());
            return new SubmitResult(false, null, null, e.getMessage());
        }
    }

    @McpTool(name = "listMyCreditRequests",
            description = "Liste les demandes de crédit (référence, montant, durée, statut, motif) du client associé au chat Telegram")
    public MyRequestsResult listMyCreditRequests(
            @McpToolParam(description = "Identifiant du chat Telegram") Long telegramChatId) {
        try {
            ClientIdentity client = linkService.require(telegramChatId);
            return new MyRequestsResult(true, null, creditService.listForClient(client));
        } catch (BusinessException e) {
            return new MyRequestsResult(false, e.getMessage(), List.of());
        }
    }
}
