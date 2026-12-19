package net.yassine.creditservice.entities;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** One-time code generated from an authenticated Angular session, typed by the client in Telegram ("/link CODE"). */
@Entity
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TelegramLinkCode {
    @Id
    @Column(length = 16)
    private String code;
    @Column(nullable = false)
    private String clientId;
    @Column(nullable = false)
    private String clientUsername;
    private String clientFullName;
    @Column(nullable = false)
    private Instant expiresAt;
}
