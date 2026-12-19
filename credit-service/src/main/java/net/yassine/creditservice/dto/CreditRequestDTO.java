package net.yassine.creditservice.dto;

import net.yassine.creditservice.entities.Channel;
import net.yassine.creditservice.entities.CreditRequest;
import net.yassine.creditservice.entities.CreditStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record CreditRequestDTO(String reference, String clientUsername, String clientFullName,
                               BigDecimal amount, int durationMonths, CreditStatus status, Channel channel,
                               Instant createdAt, Instant decidedAt, String decidedBy, String decisionReason) {
    public static CreditRequestDTO from(CreditRequest c) {
        return new CreditRequestDTO(c.getReference(), c.getClientUsername(), c.getClientFullName(),
                c.getAmount(), c.getDurationMonths(), c.getStatus(), c.getChannel(),
                c.getCreatedAt(), c.getDecidedAt(), c.getDecidedBy(), c.getDecisionReason());
    }
}
