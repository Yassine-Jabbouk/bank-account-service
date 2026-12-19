package net.yassine.ebankservice.events;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publishes an event on Kafka once the operation is committed in the database
 * (an operation rolled back is never published).
 */
@Configuration
@Slf4j
public class OperationEventPublisher {
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;
    private final String topic;

    public OperationEventPublisher(KafkaTemplate<String, String> kafkaTemplate, JsonMapper jsonMapper,
                                   @Value("${ebank.kafka.operations-topic}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
        this.topic = topic;
    }

    @Bean
    NewTopic bankOperationsTopic() {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOperation(OperationEvent event) {
        kafkaTemplate.send(topic, event.accountId(), jsonMapper.writeValueAsString(event))
                .whenComplete((result, ex) -> {
                    if (ex != null) log.error("Kafka publication failed for operation {}", event.operationId(), ex);
                    else log.debug("Operation {} published to {}", event.operationId(), topic);
                });
    }
}
