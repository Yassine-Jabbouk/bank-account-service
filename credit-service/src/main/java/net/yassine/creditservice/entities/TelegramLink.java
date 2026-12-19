package net.yassine.creditservice.entities;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** Association between a Telegram chat and a verified E-Bank (Keycloak) identity. */
@Entity
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TelegramLink {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private String clientId;
    @Column(nullable = false)
    private String clientUsername;
    private String clientFullName;
    @Column(nullable = false, unique = true)
    private Long telegramChatId;
    private Instant linkedAt;
}
