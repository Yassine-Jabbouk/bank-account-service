package net.yassine.analyticsservice.model;

import java.time.Instant;

/** Event published by ebank-service on the "bank-operations" topic (key = accountId). */
public record OperationEvent(String operationId, String accountId, Long customerId, String type,
                             double amount, double balanceAfter, Instant date) {
    public boolean isDebit() {
        return "DEBIT".equalsIgnoreCase(type);
    }
}
