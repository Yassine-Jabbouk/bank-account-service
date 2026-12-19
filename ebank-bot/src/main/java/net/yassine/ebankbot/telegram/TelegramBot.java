package net.yassine.ebankbot.telegram;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.yassine.ebankbot.agents.TelegramCreditAgent;
import net.yassine.ebankbot.credit.CreditDraftStore;
import net.yassine.ebankbot.credit.CreditMcpClient;
import net.yassine.ebankbot.credit.CreditServiceUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageReplyMarkup;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Telegram channel ("Bot API" in the architecture). Started only when TELEGRAM_BOT_TOKEN is set.
 * <ul>
 *   <li>/link CODE: associates the chat with the E-Bank identity (code generated in Angular), through MCP</li>
 *   <li>free text: handled by the LLM agent, which collects amount and duration and prepares a draft</li>
 *   <li>"Confirmer" button: our code (not the LLM) calls the MCP tool submitCreditRequest and returns the reference</li>
 * </ul>
 */
@Component
public class TelegramBot implements LongPollingSingleThreadUpdateConsumer {
    private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);
    private static final String CONFIRM = "confirm:";
    private static final String CANCEL = "cancel:";

    private final String token;
    private final TelegramCreditAgent agent;
    private final CreditMcpClient mcp;
    private final CreditDraftStore drafts;
    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private TelegramBotsLongPollingApplication application;
    private TelegramClient telegram;

    public TelegramBot(@Value("${telegram.bot.token:}") String token, TelegramCreditAgent agent,
                       CreditMcpClient mcp, CreditDraftStore drafts) {
        this.token = token;
        this.agent = agent;
        this.mcp = mcp;
        this.drafts = drafts;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (token == null || token.isBlank()) {
            log.warn("TELEGRAM_BOT_TOKEN not set: Telegram bot disabled");
            return;
        }
        try {
            telegram = new OkHttpTelegramClient(token);
            application = new TelegramBotsLongPollingApplication();
            application.registerBot(token, this);
            log.info("Telegram bot started (long polling)");
        } catch (TelegramApiException e) {
            log.error("Unable to start the Telegram bot", e);
        }
    }

    @PreDestroy
    public void stop() throws Exception {
        if (application != null) application.close();
        workers.shutdown();
    }

    @Override
    public void consume(Update update) {
        // one virtual thread per update: a slow LLM answer does not block the other chats
        workers.submit(() -> {
            try {
                if (update.hasCallbackQuery()) onButton(update.getCallbackQuery());
                else if (update.hasMessage() && update.getMessage().hasText()) {
                    onText(update.getMessage().getChatId(), update.getMessage().getText().trim());
                }
            } catch (Exception e) {
                log.error("Error while handling Telegram update", e);
            }
        });
    }

    private void onText(long chatId, String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.startsWith("/start") || lower.startsWith("/aide") || lower.startsWith("/help")) {
            send(chatId, """
                    Bonjour 👋 Je suis l'assistant crédit E-Bank.
                    1. Associez d'abord ce compte Telegram : dans l'application web, page « Mes demandes de crédit », générez un code puis envoyez ici /link CODE.
                    2. Dites-moi ensuite le montant et la durée du crédit souhaité, par exemple : « Je veux 80000 MAD sur 36 mois ».
                    3. Demandez « où en sont mes demandes ? » pour suivre leur statut.
                    /annuler abandonne une demande en cours de préparation.""", null);
            return;
        }
        if (lower.startsWith("/link")) {
            String code = text.substring(5).trim();
            if (code.isEmpty()) {
                send(chatId, "Envoyez /link suivi du code affiché dans l'application web.", null);
                return;
            }
            try {
                var result = mcp.linkTelegramAccount(code, chatId);
                send(chatId, result.linked() ? "✅ " + result.message() + " Vous pouvez maintenant déposer une demande."
                        : "❌ " + result.message(), null);
            } catch (CreditServiceUnavailableException e) {
                send(chatId, unavailable(), null);
            }
            return;
        }
        if (lower.startsWith("/annuler")) {
            boolean had = drafts.discard(chatId);
            agent.remember(chatId, "La demande en préparation a été annulée par le client. Rien n'a été enregistré.");
            send(chatId, had ? "Demande abandonnée : rien n'a été enregistré." : "Aucune demande en préparation.", null);
            return;
        }

        Optional<CreditDraftStore.Draft> before = drafts.current(chatId);
        String answer;
        try {
            answer = agent.chat(chatId, text);
        } catch (Exception e) {
            log.error("LLM call failed for chat {}", chatId, e);
            answer = "Désolé, je ne peux pas répondre pour le moment. Réessayez dans un instant.";
        }
        send(chatId, answer, null);

        // A new draft was prepared during this turn: show the recap with explicit confirmation buttons
        Optional<CreditDraftStore.Draft> after = drafts.current(chatId);
        if (after.isPresent() && (before.isEmpty() || !before.get().id().equals(after.get().id()))) {
            var d = after.get();
            send(chatId, """
                    📋 Récapitulatif de votre demande de crédit
                    • Montant : %,.2f MAD
                    • Durée : %d mois
                    Confirmez-vous le dépôt de cette demande ?""".formatted(d.amount(), d.durationMonths()),
                    InlineKeyboardMarkup.builder().keyboardRow(new InlineKeyboardRow(
                            InlineKeyboardButton.builder().text("✅ Confirmer").callbackData(CONFIRM + d.id()).build(),
                            InlineKeyboardButton.builder().text("❌ Annuler").callbackData(CANCEL + d.id()).build()
                    )).build());
        }
    }

    private void onButton(CallbackQuery query) {
        long chatId = query.getMessage().getChatId();
        String data = query.getData() == null ? "" : query.getData();
        answer(query.getId());
        removeButtons(chatId, query.getMessage().getMessageId());

        if (data.startsWith(CANCEL)) {
            drafts.take(chatId, data.substring(CANCEL.length()));
            agent.remember(chatId, "Le client a annulé la demande. Rien n'a été enregistré.");
            send(chatId, "Demande annulée : rien n'a été enregistré.", null);
            return;
        }
        if (!data.startsWith(CONFIRM)) return;

        Optional<CreditDraftStore.Draft> draft = drafts.take(chatId, data.substring(CONFIRM.length()));
        if (draft.isEmpty()) {
            send(chatId, "Ce récapitulatif n'est plus valide (expiré ou remplacé). Rien n'a été enregistré, "
                    + "redonnez-moi le montant et la durée.", null);
            return;
        }
        var d = draft.get();
        try {
            var result = mcp.submitCreditRequest(chatId, d.amount(), d.durationMonths());
            if (result.success()) {
                agent.remember(chatId, "La demande a été enregistrée sous la référence " + result.reference() + ".");
                send(chatId, "✅ Votre demande est enregistrée.\nRéférence : " + result.reference()
                        + "\nStatut : En attente\nVous la retrouverez aussi dans votre espace E-Bank.", null);
            } else {
                send(chatId, "❌ Demande refusée par le service crédit : " + result.message(), null);
            }
        } catch (CreditServiceUnavailableException e) {
            send(chatId, unavailable(), null);
        }
    }

    private static String unavailable() {
        return "⚠️ Le service crédit est momentanément indisponible. Votre demande n'a pas été enregistrée, "
                + "merci de réessayer dans quelques minutes.";
    }

    private void send(long chatId, String text, InlineKeyboardMarkup markup) {
        try {
            String safe = text.length() > 4000 ? text.substring(0, 3997) + "..." : text;
            telegram.execute(SendMessage.builder().chatId(chatId).text(safe).replyMarkup(markup).build());
        } catch (TelegramApiException e) {
            log.error("Unable to send a Telegram message to {}", chatId, e);
        }
    }

    private void answer(String callbackId) {
        try {
            telegram.execute(AnswerCallbackQuery.builder().callbackQueryId(callbackId).build());
        } catch (TelegramApiException e) {
            log.debug("answerCallbackQuery failed", e);
        }
    }

    private void removeButtons(long chatId, Integer messageId) {
        try {
            telegram.execute(EditMessageReplyMarkup.builder().chatId(chatId).messageId(messageId)
                    .replyMarkup(InlineKeyboardMarkup.builder().keyboard(List.of()).build()).build());
        } catch (TelegramApiException e) {
            log.debug("Unable to remove buttons", e);
        }
    }
}
