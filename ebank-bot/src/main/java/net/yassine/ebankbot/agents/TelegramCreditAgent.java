package net.yassine.ebankbot.agents;

import net.yassine.ebankbot.credit.CreditAssistantTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/** LLM agent of the Telegram channel, dedicated to credit requests of the linked client. */
@Service
public class TelegramCreditAgent {
    private final ChatClient chatClient;
    private final ChatMemory chatMemory;
    private final CreditAssistantTools tools;

    public TelegramCreditAgent(ChatClient.Builder builder, ChatMemory chatMemory, CreditAssistantTools tools) {
        this.chatMemory = chatMemory;
        this.tools = tools;
        this.chatClient = builder.clone()
                .defaultSystem("""
                        Tu es l'assistant crédit de la banque E-Bank sur Telegram. Tu réponds en français, brièvement.
                        Tu aides le client à déposer une demande de crédit et à suivre ses demandes.
                        Pour une nouvelle demande :
                        1. Recueille le montant (en MAD) et la durée (en mois). Demande ce qui manque, n'invente rien.
                        2. Quand les deux sont connus, appelle prepareCreditRequest.
                        3. Explique ensuite au client de vérifier le récapitulatif et de cliquer sur « Confirmer ».
                        Tu ne peux PAS enregistrer une demande toi-même : seule la confirmation du client le fait.
                        Ne dis jamais qu'une demande est enregistrée et n'invente jamais de référence.
                        Pour le suivi, appelle getMyCreditRequests et présente les demandes de façon lisible.
                        Si un outil renvoie ÉCHEC, explique simplement le problème au client.
                        Refuse poliment les sujets sans rapport avec le crédit E-Bank.
                        """)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }

    public String chat(long chatId, String message) {
        return chatClient.prompt(message)
                .tools(tools)
                .toolContext(Map.of(CreditAssistantTools.CHAT_ID, chatId))
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId(chatId)))
                .call()
                .content();
    }

    /** Keeps the LLM aware of what happened through the buttons (confirmation, cancellation). */
    public void remember(long chatId, String event) {
        chatMemory.add(conversationId(chatId), List.of(new AssistantMessage(event)));
    }

    private static String conversationId(long chatId) {
        return "telegram-" + chatId;
    }
}
