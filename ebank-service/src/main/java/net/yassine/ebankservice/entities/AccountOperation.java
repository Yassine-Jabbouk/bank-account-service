package net.yassine.ebankservice.entities;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AccountOperation {
    @Id
    private String id;
    @Column(nullable = false)
    private String accountId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OperationType type;
    private double amount;
    private double balanceAfter;
    private String description;
    @Column(nullable = false)
    private Instant date;
}
