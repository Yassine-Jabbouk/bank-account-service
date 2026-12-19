package net.yassine.analyticsservice;

import net.yassine.analyticsservice.model.AccountStats;
import net.yassine.analyticsservice.model.StatsUpdate;
import net.yassine.analyticsservice.streams.OperationsTopology;
import org.apache.kafka.common.serialization.StringSerializer;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.StreamsConfig;
import org.apache.kafka.streams.TestInputTopic;
import org.apache.kafka.streams.TopologyTestDriver;
import org.apache.kafka.streams.state.KeyValueStore;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OperationsTopologyTest {

    private static String event(String id, String account, String type, double amount, Instant date) {
        return """
                {"operationId":"%s","accountId":"%s","customerId":1,"type":"%s","amount":%s,"balanceAfter":0,"date":"%s"}
                """.formatted(id, account, type, amount, date);
    }

    @Test
    void computesCountsAndCumulatedAmountsPerAccountAndPeriod() {
        StreamsBuilder builder = new StreamsBuilder();
        List<StatsUpdate> pushed = new ArrayList<>();
        OperationsTopology.build(builder, "bank-operations", Duration.ofMinutes(1), pushed::add);

        Properties props = new Properties();
        props.put(StreamsConfig.APPLICATION_ID_CONFIG, "test");
        props.put(StreamsConfig.BOOTSTRAP_SERVERS_CONFIG, "dummy:9092");
        props.put(StreamsConfig.STATESTORE_CACHE_MAX_BYTES_CONFIG, 0);

        try (TopologyTestDriver driver = new TopologyTestDriver(builder.build(), props)) {
            TestInputTopic<String, String> input = driver.createInputTopic("bank-operations",
                    new StringSerializer(), new StringSerializer());
            Instant t0 = Instant.parse("2026-12-19T10:00:05Z");
            input.pipeInput("A1", event("o1", "A1", "CREDIT", 1000, t0), t0);
            input.pipeInput("A1", event("o2", "A1", "DEBIT", 250.5, t0.plusSeconds(10)), t0.plusSeconds(10));
            input.pipeInput("A2", event("o3", "A2", "DEBIT", 99.99, t0.plusSeconds(20)), t0.plusSeconds(20));
            // next period for A1
            input.pipeInput("A1", event("o4", "A1", "CREDIT", 10, t0.plusSeconds(70)), t0.plusSeconds(70));

            KeyValueStore<String, AccountStats> totals = driver.getKeyValueStore(OperationsTopology.TOTALS_STORE);
            AccountStats a1 = totals.get("A1");
            assertEquals(3, a1.operationsCount());
            assertEquals(1, a1.debitCount());
            assertEquals(250.5, a1.totalDebit());
            assertEquals(1010.0, a1.totalCredit());
            assertEquals(99.99, totals.get("A2").totalDebit());

            List<AccountStats> a1Windows = pushed.stream()
                    .filter(u -> u.kind().equals("WINDOW") && u.stats().accountId().equals("A1"))
                    .map(StatsUpdate::stats).toList();
            AccountStats lastWindow = a1Windows.getLast();
            assertEquals(Instant.parse("2026-12-19T10:01:00Z"), lastWindow.windowStart());
            assertEquals(1, lastWindow.operationsCount());
            assertTrue(pushed.stream().anyMatch(u -> u.kind().equals("TOTAL")));
        }
    }
}
