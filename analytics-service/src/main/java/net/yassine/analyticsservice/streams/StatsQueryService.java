package net.yassine.analyticsservice.streams;

import net.yassine.analyticsservice.model.AccountStats;
import org.apache.kafka.streams.KafkaStreams;
import org.apache.kafka.streams.StoreQueryParameters;
import org.apache.kafka.streams.errors.InvalidStateStoreException;
import org.apache.kafka.streams.state.QueryableStoreTypes;
import org.apache.kafka.streams.state.ReadOnlyKeyValueStore;
import org.apache.kafka.streams.state.ReadOnlyWindowStore;
import org.springframework.kafka.config.StreamsBuilderFactoryBean;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Interactive queries on the Kafka Streams state stores. */
@Service
public class StatsQueryService {
    private final StreamsBuilderFactoryBean factoryBean;

    public StatsQueryService(StreamsBuilderFactoryBean factoryBean) {
        this.factoryBean = factoryBean;
    }

    public List<AccountStats> totals() {
        List<AccountStats> result = new ArrayList<>();
        try {
            ReadOnlyKeyValueStore<String, AccountStats> store = streams().store(StoreQueryParameters
                    .fromNameAndType(OperationsTopology.TOTALS_STORE, QueryableStoreTypes.keyValueStore()));
            try (var it = store.all()) {
                it.forEachRemaining(kv -> result.add(kv.value));
            }
        } catch (InvalidStateStoreException | IllegalStateException e) {
            // stream not running yet (starting or rebalancing): return what we have
        }
        result.sort(Comparator.comparingLong(AccountStats::operationsCount).reversed());
        return result;
    }

    public List<AccountStats> windows(Instant from, Instant to) {
        List<AccountStats> result = new ArrayList<>();
        try {
            ReadOnlyWindowStore<String, AccountStats> store = streams().store(StoreQueryParameters
                    .fromNameAndType(OperationsTopology.WINDOWS_STORE, QueryableStoreTypes.windowStore()));
            try (var it = store.fetchAll(from, to)) {
                it.forEachRemaining(kv -> result.add(kv.value.withWindow(
                        kv.key.window().startTime(), kv.key.window().endTime())));
            }
        } catch (InvalidStateStoreException | IllegalStateException e) {
            // not ready
        }
        result.sort(Comparator.comparing(AccountStats::windowStart).reversed()
                .thenComparing(AccountStats::accountId));
        return result;
    }

    public String state() {
        KafkaStreams ks = factoryBean.getKafkaStreams();
        return ks == null ? "NOT_STARTED" : ks.state().name();
    }

    private KafkaStreams streams() {
        KafkaStreams ks = factoryBean.getKafkaStreams();
        if (ks == null) throw new IllegalStateException("Kafka Streams not started");
        return ks;
    }
}
