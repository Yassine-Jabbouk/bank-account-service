package net.yassine.analyticsservice.streams;

import net.yassine.analyticsservice.web.StatsBroadcaster;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.streams.StreamsBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafkaStreams;
import org.springframework.kafka.config.TopicBuilder;

import java.time.Duration;

@Configuration
@EnableKafkaStreams
public class StreamsConfig {
    private final String topic;
    private final Duration windowSize;
    private final StatsBroadcaster broadcaster;

    public StreamsConfig(@Value("${analytics.operations-topic}") String topic,
                         @Value("${analytics.window-size}") Duration windowSize,
                         StatsBroadcaster broadcaster) {
        this.topic = topic;
        this.windowSize = windowSize;
        this.broadcaster = broadcaster;
    }

    /** Created here too so that the stream can start even before ebank-service has published anything. */
    @Bean
    NewTopic bankOperationsTopic() {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }

    @Autowired
    void buildTopology(StreamsBuilder builder) {
        OperationsTopology.build(builder, topic, windowSize, broadcaster::publish);
    }

    public Duration windowSize() {
        return windowSize;
    }
}
