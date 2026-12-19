package net.yassine.creditservice.dto;

import java.time.Instant;

public record TelegramLinkCodeDTO(String code, Instant expiresAt, String command) {
}
