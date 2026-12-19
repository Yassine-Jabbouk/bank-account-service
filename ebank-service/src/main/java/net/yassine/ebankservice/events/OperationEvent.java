package net.yassine.ebankservice.events;

import net.yassine.ebankservice.entities.AccountOperation;

import java.time.Instant;

/** Message published on the "bank-operations" Kafka topic (key = accountId). */
public record OperationEvent(String operationId, String accountId, Long customerId, String type,
                             double amount, double balanceAfter, Instant date) {
    public static OperationEvent of(AccountOperation op, Long customerId) {
        return new OperationEvent(op.getId(), op.getAccountId(), customerId, op.getType().name(),
                op.getAmount(), op.getBalanceAfter(), op.getDate());
    }
}
