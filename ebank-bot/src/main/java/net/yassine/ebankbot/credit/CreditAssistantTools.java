package net.yassine.ebankbot.credit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

/**
 * Tools given to the LLM in Telegram conversations. The chat id is read from the ToolContext
 * (set by our code from the Telegram update) and is not a parameter the model can choose.
 * There is deliberately no "submit" tool: submission only happens when the client clicks "Confirmer".
 */
@Component
public class CreditAssistantTools {
    private static final Logger log = LoggerFactory.getLogger(CreditAssistantTools.class);
    public static final String CHAT_ID = "telegramChatId";

    private final CreditMcpClient mcp;
    private final CreditDraftStore drafts;

    public CreditAssistantTools(CreditMcpClient mcp, CreditDraftStore drafts) {
        this.mcp = mcp;
        this.drafts = drafts;
    }

    @Tool(description = """
            Prépare une demande de crédit à partir du montant (MAD) et de la durée (mois) donnés par le client.
            N'enregistre RIEN : le système affiche ensuite un récapitulatif avec les boutons Confirmer / Annuler.
            Appeler uniquement quand le montant ET la durée sont connus.""")
    public String prepareCreditRequest(@ToolParam(description = "Montant du crédit en MAD") double amount,
                                       @ToolParam(description = "Durée du crédit en mois") int durationMonths,
                                       ToolContext context) {
        long chatId = chatId(context);
        try {
            var link = mcp.getLinkedClient(chatId);
            if (!link.linked()) {
                return "ÉCHEC : ce compte Telegram n'est pas associé à un client E-Bank. Le client doit se connecter "
                        + "à l'application web, ouvrir « Mes demandes de crédit », générer un code puis envoyer /link CODE.";
            }
            var validation = mcp.validateCreditRequest(amount, durationMonths);
            if (!validation.valid()) {
                return "ÉCHEC : demande invalide : " + validation.message() + " Demande au client de corriger.";
            }
            drafts.put(chatId, amount, durationMonths);
            return "OK : récapitulatif prêt pour " + link.clientName() + " (" + amount + " MAD sur " + durationMonths
                    + " mois). Le système va afficher les boutons Confirmer / Annuler. "
                    + "Dis au client de vérifier puis de cliquer sur Confirmer. N'affirme pas que la demande est enregistrée.";
        } catch (CreditServiceUnavailableException e) {
            return "ÉCHEC : le service crédit est indisponible pour le moment. Invite le client à réessayer plus tard.";
        }
    }

    @Tool(description = "Liste les demandes de crédit du client (référence, montant, durée, statut, motif de décision).")
    public String getMyCreditRequests(ToolContext context) {
        long chatId = chatId(context);
        try {
            var result = mcp.listMyCreditRequests(chatId);
            if (!result.success()) return "ÉCHEC : " + result.message();
            if (result.requests().isEmpty()) return "Le client n'a aucune demande de crédit.";
            return result.requests().stream()
                    .map(r -> "- %s : %.2f MAD sur %d mois, statut %s (canal %s, déposée le %s)%s".formatted(
                            r.reference(), r.amount(), r.durationMonths(), r.status(), r.channel(), r.createdAt(),
                            r.decisionReason() == null ? "" : ", motif : " + r.decisionReason()))
                    .collect(Collectors.joining("\n"));
        } catch (CreditServiceUnavailableException e) {
            return "ÉCHEC : le service crédit est indisponible pour le moment.";
        }
    }

    private static long chatId(ToolContext context) {
        Object id = context.getContext().get(CHAT_ID);
        if (!(id instanceof Long chatId)) throw new IllegalStateException("No Telegram chat in tool context");
        return chatId;
    }
}
