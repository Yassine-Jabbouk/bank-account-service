package net.yassine.ebankservice.service;

import net.yassine.ebankservice.entities.AccountOperation;
import net.yassine.ebankservice.entities.BankAccount;
import net.yassine.ebankservice.entities.OperationType;
import net.yassine.ebankservice.events.OperationEvent;
import net.yassine.ebankservice.repositories.AccountOperationRepository;
import net.yassine.ebankservice.repositories.BankAccountRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class OperationService {
    private final BankAccountRepository accountRepository;
    private final AccountOperationRepository operationRepository;
    private final ApplicationEventPublisher events;
    private final OperationService self; // proxied self, so that record() stays transactional when called from simulate()

    public OperationService(BankAccountRepository accountRepository, AccountOperationRepository operationRepository,
                            ApplicationEventPublisher events, @Lazy OperationService self) {
        this.self = self;
        this.accountRepository = accountRepository;
        this.operationRepository = operationRepository;
        this.events = events;
    }

    /** Records an operation, updates the balance, then (after commit) publishes it on Kafka. */
    @Transactional
    public AccountOperation record(String accountId, OperationType type, double amount, String description) {
        if (amount <= 0) throw new IllegalArgumentException("Le montant doit être positif.");
        BankAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Compte introuvable : " + accountId));
        if (type == OperationType.DEBIT && account.getBalance() < amount) {
            throw new IllegalArgumentException("Solde insuffisant.");
        }
        account.setBalance(type == OperationType.DEBIT ? account.getBalance() - amount : account.getBalance() + amount);
        accountRepository.save(account);
        AccountOperation op = operationRepository.save(AccountOperation.builder()
                .id(UUID.randomUUID().toString())
                .accountId(accountId)
                .type(type)
                .amount(amount)
                .balanceAfter(account.getBalance())
                .description(description)
                .date(Instant.now())
                .build());
        events.publishEvent(OperationEvent.of(op, account.getCustomerId()));
        return op;
    }

    public List<AccountOperation> history(String accountId) {
        return operationRepository.findByAccountIdOrderByDateDesc(accountId);
    }

    /** Demo helper: random debits/credits on existing accounts, to feed the real-time dashboard. */
    public List<AccountOperation> simulate(int count) {
        List<BankAccount> accounts = accountRepository.findAll();
        if (accounts.isEmpty()) return List.of();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        return java.util.stream.IntStream.range(0, count).mapToObj(i -> {
            BankAccount acc = accounts.get(rnd.nextInt(accounts.size()));
            OperationType type = rnd.nextBoolean() ? OperationType.CREDIT : OperationType.DEBIT;
            double amount = Math.round(rnd.nextDouble(50, 2000) * 100) / 100.0;
            try {
                return self.record(acc.getId(), type, amount, "Opération simulée");
            } catch (IllegalArgumentException e) {
                return self.record(acc.getId(), OperationType.CREDIT, amount, "Opération simulée");
            }
        }).toList();
    }
}
