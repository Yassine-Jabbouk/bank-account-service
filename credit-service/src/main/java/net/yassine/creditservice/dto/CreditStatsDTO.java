package net.yassine.creditservice.dto;

import java.time.Instant;
import java.util.Map;

/**
 * Advisor dashboard indicators for requests submitted in [from, to).
 * averageDecisionDelaySeconds is computed only on processed (accepted or rejected) requests.
 */
public record CreditStatsDTO(Instant from, Instant to, long total, long pending, long accepted, long rejected,
                             Double averageDecisionDelaySeconds, Map<String, Long> byChannel) {
}
