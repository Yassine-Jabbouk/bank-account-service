package net.yassine.analyticsservice.web;

import net.yassine.analyticsservice.model.AccountStats;
import net.yassine.analyticsservice.streams.StatsQueryService;
import net.yassine.analyticsservice.streams.StreamsConfig;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsRestController {
    private final StatsQueryService queries;
    private final StatsBroadcaster broadcaster;
    private final StreamsConfig config;

    public AnalyticsRestController(StatsQueryService queries, StatsBroadcaster broadcaster, StreamsConfig config) {
        this.queries = queries;
        this.broadcaster = broadcaster;
        this.config = config;
    }

    /** Per account, since the stream started: number of operations, cumulated debits and credits. */
    @GetMapping("/accounts")
    public List<AccountStats> totals() {
        return queries.totals();
    }

    /** Per account and per period (tumbling windows) over the last N minutes. */
    @GetMapping("/periods")
    public List<AccountStats> periods(@RequestParam(defaultValue = "60") long minutes) {
        Instant now = Instant.now();
        return queries.windows(now.minus(Duration.ofMinutes(Math.min(Math.max(minutes, 1), 24 * 60))), now);
    }

    @GetMapping("/info")
    public Map<String, Object> info() {
        return Map.of("streamState", queries.state(), "windowSizeSeconds", config.windowSize().toSeconds());
    }

    /** Server-sent events: one "stats" event per indicator update. */
    @GetMapping(path = "/stream", produces = "text/event-stream")
    public SseEmitter stream() {
        return broadcaster.subscribe();
    }
}
