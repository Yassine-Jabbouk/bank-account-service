package net.yassine.analyticsservice.streams;

import lombok.extern.slf4j.Slf4j;
import net.yassine.analyticsservice.model.AccountStats;
import net.yassine.analyticsservice.model.OperationEvent;
import net.yassine.analyticsservice.model.StatsUpdate;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.kstream.*;
import org.apache.kafka.streams.state.KeyValueStore;
import org.apache.kafka.streams.state.WindowStore;
import org.apache.kafka.common.utils.Bytes;

import java.time.Duration;
import java.util.function.Consumer;

/**
 * Kafka Streams topology:
 * bank-operations --> per account totals (KTable "account-totals")
 *                 --> per account and per period (tumbling window, KTable "account-window-stats")
 * Every update is also pushed to the listener (server-sent events to the Angular dashboard).
 */
@Slf4j
public final class OperationsTopology {
    public static final String TOTALS_STORE = "account-totals";
    public static final String WINDOWS_STORE = "account-window-stats";

    private OperationsTopology() {
    }

    public static void build(StreamsBuilder builder, String topic, Duration windowSize, Consumer<StatsUpdate> listener) {
        var eventSerde = JsonSerde.of(OperationEvent.class);
        var statsSerde = JsonSerde.of(AccountStats.class);

        KStream<String, OperationEvent> operations = builder
                .stream(topic, Consumed.with(Serdes.String(), Serdes.String()))
                .mapValues(OperationsTopology::parse)
                .filter((accountId, event) -> event != null && accountId != null);

        KGroupedStream<String, OperationEvent> byAccount =
                operations.groupByKey(Grouped.with(Serdes.String(), eventSerde));

        KTable<String, AccountStats> totals = byAccount.aggregate(
                AccountStats::empty,
                (accountId, event, stats) -> stats.add(event),
                Materialized.<String, AccountStats, KeyValueStore<Bytes, byte[]>>as(TOTALS_STORE)
                        .withKeySerde(Serdes.String()).withValueSerde(statsSerde));

        KTable<Windowed<String>, AccountStats> perPeriod = byAccount
                .windowedBy(TimeWindows.ofSizeAndGrace(windowSize, Duration.ofSeconds(30)))
                .aggregate(
                        AccountStats::empty,
                        (accountId, event, stats) -> stats.add(event),
                        Materialized.<String, AccountStats, WindowStore<Bytes, byte[]>>as(WINDOWS_STORE)
                                .withKeySerde(Serdes.String()).withValueSerde(statsSerde));

        totals.toStream().foreach((accountId, stats) -> listener.accept(new StatsUpdate("TOTAL", stats)));
        perPeriod.toStream().foreach((window, stats) -> listener.accept(new StatsUpdate("WINDOW",
                stats.withWindow(window.window().startTime(), window.window().endTime()))));
    }

    private static OperationEvent parse(String json) {
        try {
            return JsonSerde.MAPPER.readValue(json, OperationEvent.class);
        } catch (Exception e) {
            log.warn("Ignoring malformed operation event: {}", json);
            return null;
        }
    }
}
