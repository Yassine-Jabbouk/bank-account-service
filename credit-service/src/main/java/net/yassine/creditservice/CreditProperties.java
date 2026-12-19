package net.yassine.creditservice;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.time.Duration;

@ConfigurationProperties(prefix = "credit")
public record CreditProperties(Rules rules, Duration telegramLinkCodeTtl) {
    public record Rules(BigDecimal minAmount, BigDecimal maxAmount, int minDurationMonths, int maxDurationMonths) {
    }
}
