package net.yassine.creditservice.dto;

import java.time.Instant;

public record TelegramLinkStatusDTO(boolean linked, Instant linkedAt) {
}
