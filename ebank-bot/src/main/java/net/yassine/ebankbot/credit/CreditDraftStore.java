package net.yassine.ebankbot.credit;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Credit requests being prepared in Telegram, kept only in the chatbot's memory.
 * Nothing is sent to the credit service until the client clicks "Confirmer":
 * an interrupted conversation (no confirmation, cancel, expiry, restart) creates no request.
 */
@Component
public class CreditDraftStore {
    private static final Duration TTL = Duration.ofMinutes(10);

    public record Draft(String id, long chatId, double amount, int durationMonths, Instant createdAt) {
        boolean expired() {
            return createdAt.plus(TTL).isBefore(Instant.now());
        }
    }

    private final Map<Long, Draft> drafts = new ConcurrentHashMap<>();

    public Draft put(long chatId, double amount, int durationMonths) {
        Draft draft = new Draft(UUID.randomUUID().toString().substring(0, 8), chatId, amount, durationMonths, Instant.now());
        drafts.put(chatId, draft); // replaces any previous unconfirmed draft
        return draft;
    }

    public Optional<Draft> current(long chatId) {
        Draft d = drafts.get(chatId);
        if (d != null && d.expired()) {
            drafts.remove(chatId, d);
            return Optional.empty();
        }
        return Optional.ofNullable(d);
    }

    /** Removes and returns the draft only if it is the one the client confirmed and it has not expired. */
    public Optional<Draft> take(long chatId, String draftId) {
        Draft d = drafts.get(chatId);
        if (d == null || !d.id().equals(draftId)) return Optional.empty();
        drafts.remove(chatId, d);
        return d.expired() ? Optional.empty() : Optional.of(d);
    }

    public boolean discard(long chatId) {
        return drafts.remove(chatId) != null;
    }
}
