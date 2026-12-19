package net.yassine.creditservice.services;

import lombok.extern.slf4j.Slf4j;
import net.yassine.creditservice.CreditProperties;
import net.yassine.creditservice.dto.CreditRequestDTO;
import net.yassine.creditservice.dto.CreditStatsDTO;
import net.yassine.creditservice.dto.DecisionDTO;
import net.yassine.creditservice.entities.Channel;
import net.yassine.creditservice.entities.CreditRequest;
import net.yassine.creditservice.entities.CreditStatus;
import net.yassine.creditservice.repositories.CreditRequestRepository;
import net.yassine.creditservice.security.ClientIdentity;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Single entry point for credit requests: both channels (Angular and Telegram/MCP) go through
 * {@link #submit}, so they share the same validation rules and identity binding.
 */
@Service
@Slf4j
public class CreditRequestService {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter REF_DATE = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final CreditRequestRepository repository;
    private final CreditProperties.Rules rules;
    private final SecureRandom random = new SecureRandom();

    public CreditRequestService(CreditRequestRepository repository, CreditProperties properties) {
        this.repository = repository;
        this.rules = properties.rules();
    }

    @Transactional
    public CreditRequestDTO submit(ClientIdentity client, BigDecimal amount, Integer durationMonths, Channel channel) {
        validate(amount, durationMonths);
        Instant now = Instant.now();
        CreditRequest request = CreditRequest.builder()
                .reference(newReference(now))
                .clientId(client.clientId())
                .clientUsername(client.username())
                .clientFullName(client.fullName())
                .amount(amount.setScale(2, java.math.RoundingMode.UNNECESSARY))
                .durationMonths(durationMonths)
                .status(CreditStatus.PENDING)
                .channel(channel)
                .createdAt(now)
                .build();
        CreditRequest saved = repository.save(request);
        log.info("Credit request {} submitted by {} via {} ({} over {} months)",
                saved.getReference(), client.username(), channel, amount, durationMonths);
        return CreditRequestDTO.from(saved);
    }

    public void validate(BigDecimal amount, Integer durationMonths) {
        if (amount == null || durationMonths == null) {
            throw BusinessException.badRequest("Le montant et la durée sont obligatoires.");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw BusinessException.badRequest("Le montant ne peut pas avoir plus de 2 décimales.");
        }
        if (amount.compareTo(rules.minAmount()) < 0 || amount.compareTo(rules.maxAmount()) > 0) {
            throw BusinessException.badRequest("Le montant doit être compris entre %s et %s MAD."
                    .formatted(rules.minAmount().toPlainString(), rules.maxAmount().toPlainString()));
        }
        if (durationMonths < rules.minDurationMonths() || durationMonths > rules.maxDurationMonths()) {
            throw BusinessException.badRequest("La durée doit être comprise entre %d et %d mois."
                    .formatted(rules.minDurationMonths(), rules.maxDurationMonths()));
        }
    }

    @Transactional(readOnly = true)
    public List<CreditRequestDTO> listForClient(ClientIdentity client) {
        return repository.findByClientIdOrderByCreatedAtDesc(client.clientId()).stream()
                .map(CreditRequestDTO::from).toList();
    }

    /** A client may only read its own requests; an advisor may read any request. */
    @Transactional(readOnly = true)
    public CreditRequestDTO getForCaller(String reference, ClientIdentity caller, boolean isAdvisor) {
        CreditRequest request = find(reference);
        if (!isAdvisor && !request.getClientId().equals(caller.clientId())) {
            log.warn("Access denied: {} tried to read credit request {}", caller.username(), reference);
            throw BusinessException.forbidden("Vous n'avez pas accès à cette demande.");
        }
        return CreditRequestDTO.from(request);
    }

    @Transactional(readOnly = true)
    public List<CreditRequestDTO> search(Instant from, Instant to, CreditStatus status) {
        return repository.search(from, to, status).stream().map(CreditRequestDTO::from).toList();
    }

    @Transactional
    public CreditRequestDTO decide(String reference, DecisionDTO decision, String advisorUsername) {
        CreditRequest request = find(reference);
        if (request.getStatus() != CreditStatus.PENDING) {
            throw BusinessException.conflict("La demande %s a déjà été traitée (%s)."
                    .formatted(reference, request.getStatus()));
        }
        request.setStatus(decision.decision() == DecisionDTO.Decision.ACCEPT ? CreditStatus.ACCEPTED : CreditStatus.REJECTED);
        request.setDecisionReason(decision.reason().trim());
        request.setDecidedBy(advisorUsername);
        request.setDecidedAt(Instant.now());
        try {
            CreditRequest saved = repository.saveAndFlush(request);
            log.info("Credit request {} {} by {}", reference, saved.getStatus(), advisorUsername);
            return CreditRequestDTO.from(saved);
        } catch (OptimisticLockingFailureException e) {
            throw BusinessException.conflict("La demande %s vient d'être traitée par un autre conseiller.".formatted(reference));
        }
    }

    @Transactional(readOnly = true)
    public CreditStatsDTO stats(Instant from, Instant to) {
        List<CreditRequest> requests = repository.findSubmittedBetween(from, to);
        long pending = requests.stream().filter(r -> r.getStatus() == CreditStatus.PENDING).count();
        long accepted = requests.stream().filter(r -> r.getStatus() == CreditStatus.ACCEPTED).count();
        long rejected = requests.stream().filter(r -> r.getStatus() == CreditStatus.REJECTED).count();
        Double avgDelay = requests.stream()
                .filter(r -> r.getStatus() != CreditStatus.PENDING && r.getDecidedAt() != null)
                .mapToLong(r -> Duration.between(r.getCreatedAt(), r.getDecidedAt()).toSeconds())
                .average().stream().boxed().findFirst().orElse(null);
        Map<String, Long> byChannel = new LinkedHashMap<>();
        for (Channel c : Channel.values()) {
            byChannel.put(c.name(), requests.stream().filter(r -> r.getChannel() == c).count());
        }
        return new CreditStatsDTO(from, to, requests.size(), pending, accepted, rejected, avgDelay, byChannel);
    }

    private CreditRequest find(String reference) {
        return repository.findByReference(reference)
                .orElseThrow(() -> BusinessException.notFound("Demande %s introuvable.".formatted(reference)));
    }

    private String newReference(Instant now) {
        String reference;
        do {
            StringBuilder sb = new StringBuilder("CR-").append(REF_DATE.format(now)).append('-');
            for (int i = 0; i < 6; i++) sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            reference = sb.toString();
        } while (repository.findByReference(reference).isPresent());
        return reference;
    }
}
