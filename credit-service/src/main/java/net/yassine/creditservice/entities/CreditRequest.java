package net.yassine.creditservice.entities;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "credit_request", indexes = {
        @Index(name = "idx_credit_client", columnList = "clientUsername"),
        @Index(name = "idx_credit_created", columnList = "createdAt")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CreditRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String reference;

    /** Verified identity of the client: Keycloak "sub" and username taken from the token, never from the request body. */
    @Column(nullable = false)
    private String clientId;
    @Column(nullable = false)
    private String clientUsername;
    private String clientFullName;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false)
    private int durationMonths;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CreditStatus status;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Channel channel;

    @Column(nullable = false)
    private Instant createdAt;
    private Instant decidedAt;
    private String decidedBy;
    @Column(length = 1000)
    private String decisionReason;

    /** Optimistic locking: two advisors cannot decide the same request concurrently. */
    @Version
    private Long version;
}
