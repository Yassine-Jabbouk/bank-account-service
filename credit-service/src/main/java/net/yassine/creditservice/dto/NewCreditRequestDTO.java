package net.yassine.creditservice.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Body sent by Angular. The client identity is NOT part of it: it comes from the JWT. */
public record NewCreditRequestDTO(@NotNull @Positive BigDecimal amount, @NotNull @Positive Integer durationMonths) {
}
