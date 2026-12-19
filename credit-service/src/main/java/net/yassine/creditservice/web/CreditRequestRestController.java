package net.yassine.creditservice.web;

import jakarta.validation.Valid;
import net.yassine.creditservice.dto.CreditRequestDTO;
import net.yassine.creditservice.dto.CreditStatsDTO;
import net.yassine.creditservice.dto.DecisionDTO;
import net.yassine.creditservice.dto.NewCreditRequestDTO;
import net.yassine.creditservice.entities.Channel;
import net.yassine.creditservice.entities.CreditStatus;
import net.yassine.creditservice.security.ClientIdentity;
import net.yassine.creditservice.services.BusinessException;
import net.yassine.creditservice.services.CreditRequestService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@RestController
@RequestMapping("/api/credit-requests")
public class CreditRequestRestController {
    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");
    private final CreditRequestService service;

    public CreditRequestRestController(CreditRequestService service) {
        this.service = service;
    }

    /** Client: submit a credit request from Angular. Identity comes from the token. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreditRequestDTO submit(@Valid @RequestBody NewCreditRequestDTO body, @AuthenticationPrincipal Jwt jwt) {
        return service.submit(ClientIdentity.fromJwt(jwt), body.amount(), body.durationMonths(), Channel.WEB);
    }

    /** Client: only its own requests, whatever the channel used. */
    @GetMapping("/mine")
    public List<CreditRequestDTO> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.listForClient(ClientIdentity.fromJwt(jwt));
    }

    @GetMapping("/{reference}")
    public CreditRequestDTO one(@PathVariable String reference, JwtAuthenticationToken auth) {
        boolean advisor = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_CONSEILLER"));
        return service.getForCaller(reference, ClientIdentity.fromJwt(auth.getToken()), advisor);
    }

    /** Advisor: all requests, filtered by submission period (inclusive dates) and status. */
    @GetMapping
    public List<CreditRequestDTO> search(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) CreditStatus status) {
        return service.search(start(from), end(to), status);
    }

    @PutMapping("/{reference}/decision")
    public CreditRequestDTO decide(@PathVariable String reference, @Valid @RequestBody DecisionDTO decision,
                                   JwtAuthenticationToken auth) {
        return service.decide(reference, decision, ClientIdentity.fromJwt(auth.getToken()).username());
    }

    @GetMapping("/stats")
    public CreditStatsDTO stats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw BusinessException.badRequest("La date de début doit précéder la date de fin.");
        }
        return service.stats(start(from), end(to));
    }

    private static Instant start(LocalDate from) {
        return from == null ? Instant.EPOCH : from.atStartOfDay(ZONE).toInstant();
    }

    private static Instant end(LocalDate to) {
        return to == null ? Instant.parse("9999-12-31T00:00:00Z") : to.plusDays(1).atStartOfDay(ZONE).toInstant();
    }
}
