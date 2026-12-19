package net.yassine.analyticsservice.model;

import java.time.Instant;

/**
 * Indicators of one account, either since the beginning (windowStart == null) or for one period (time window).
 */
public record AccountStats(String accountId, long operationsCount, long debitCount, long creditCount,
                           double totalDebit, double totalCredit, Instant lastOperationAt,
                           Instant windowStart, Instant windowEnd) {

    public static AccountStats empty() {
        return new AccountStats(null, 0, 0, 0, 0, 0, null, null, null);
    }

    public AccountStats add(OperationEvent e) {
        boolean debit = e.isDebit();
        Instant last = lastOperationAt == null || (e.date() != null && e.date().isAfter(lastOperationAt))
                ? e.date() : lastOperationAt;
        return new AccountStats(e.accountId(), operationsCount + 1,
                debitCount + (debit ? 1 : 0), creditCount + (debit ? 0 : 1),
                round(totalDebit + (debit ? e.amount() : 0)), round(totalCredit + (debit ? 0 : e.amount())),
                last, windowStart, windowEnd);
    }

    public AccountStats withWindow(Instant start, Instant end) {
        return new AccountStats(accountId, operationsCount, debitCount, creditCount, totalDebit, totalCredit,
                lastOperationAt, start, end);
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
