package net.yassine.analyticsservice.web;

import lombok.extern.slf4j.Slf4j;
import net.yassine.analyticsservice.model.StatsUpdate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Keeps the open dashboard connections and pushes every Kafka Streams update to them (server-sent events). */
@Component
@Slf4j
public class StatsBroadcaster {
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L); // no timeout, the client reconnects if needed
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));
        try {
            emitter.send(SseEmitter.event().name("hello").data("connected"));
        } catch (IOException e) {
            emitters.remove(emitter);
        }
        return emitter;
    }

    public void publish(StatsUpdate update) {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("stats").data(update, MediaType.APPLICATION_JSON));
            } catch (Exception e) {
                emitters.remove(emitter);
                emitter.completeWithError(e);
            }
        }
    }
}
