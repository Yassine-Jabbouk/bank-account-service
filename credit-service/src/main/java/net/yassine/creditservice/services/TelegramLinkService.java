package net.yassine.creditservice.services;

import lombok.extern.slf4j.Slf4j;
import net.yassine.creditservice.CreditProperties;
import net.yassine.creditservice.dto.TelegramLinkCodeDTO;
import net.yassine.creditservice.dto.TelegramLinkStatusDTO;
import net.yassine.creditservice.entities.TelegramLink;
import net.yassine.creditservice.entities.TelegramLinkCode;
import net.yassine.creditservice.repositories.TelegramLinkCodeRepository;
import net.yassine.creditservice.repositories.TelegramLinkRepository;
import net.yassine.creditservice.security.ClientIdentity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Links a Telegram chat to an E-Bank identity. The code is generated from an authenticated Angular
 * session (so the identity comes from Keycloak) and then typed in Telegram, which proves control of the chat.
 */
@Service
@Slf4j
public class TelegramLinkService {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final TelegramLinkRepository linkRepository;
    private final TelegramLinkCodeRepository codeRepository;
    private final Duration codeTtl;
    private final SecureRandom random = new SecureRandom();

    public TelegramLinkService(TelegramLinkRepository linkRepository, TelegramLinkCodeRepository codeRepository,
                               CreditProperties properties) {
        this.linkRepository = linkRepository;
        this.codeRepository = codeRepository;
        this.codeTtl = properties.telegramLinkCodeTtl();
    }

    @Transactional
    public TelegramLinkCodeDTO createCode(ClientIdentity client) {
        codeRepository.deleteByClientId(client.clientId());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        TelegramLinkCode code = codeRepository.save(TelegramLinkCode.builder()
                .code(sb.toString())
                .clientId(client.clientId())
                .clientUsername(client.username())
                .clientFullName(client.fullName())
                .expiresAt(Instant.now().plus(codeTtl))
                .build());
        return new TelegramLinkCodeDTO(code.getCode(), code.getExpiresAt(), "/link " + code.getCode());
    }

    @Transactional(readOnly = true)
    public TelegramLinkStatusDTO status(ClientIdentity client) {
        return linkRepository.findByClientId(client.clientId())
                .map(l -> new TelegramLinkStatusDTO(true, l.getLinkedAt()))
                .orElse(new TelegramLinkStatusDTO(false, null));
    }

    @Transactional
    public void unlink(ClientIdentity client) {
        linkRepository.findByClientId(client.clientId()).ifPresent(linkRepository::delete);
    }

    /** Called by the chatbot (through MCP) when the client types "/link CODE" in Telegram. */
    @Transactional
    public ClientIdentity link(String rawCode, Long chatId) {
        if (rawCode == null || chatId == null) throw BusinessException.badRequest("Code ou chat Telegram manquant.");
        TelegramLinkCode code = codeRepository.findById(rawCode.trim().toUpperCase())
                .orElseThrow(() -> BusinessException.badRequest("Code de liaison invalide."));
        codeRepository.delete(code); // single use
        if (code.getExpiresAt().isBefore(Instant.now())) {
            throw BusinessException.badRequest("Code de liaison expiré. Générez-en un nouveau depuis l'application.");
        }
        linkRepository.findByClientId(code.getClientId()).ifPresent(linkRepository::delete);
        linkRepository.findByTelegramChatId(chatId).ifPresent(linkRepository::delete);
        linkRepository.flush();
        linkRepository.save(TelegramLink.builder()
                .clientId(code.getClientId())
                .clientUsername(code.getClientUsername())
                .clientFullName(code.getClientFullName())
                .telegramChatId(chatId)
                .linkedAt(Instant.now())
                .build());
        log.info("Telegram chat {} linked to client {}", chatId, code.getClientUsername());
        return new ClientIdentity(code.getClientId(), code.getClientUsername(), code.getClientFullName());
    }

    @Transactional(readOnly = true)
    public Optional<ClientIdentity> resolve(Long chatId) {
        if (chatId == null) return Optional.empty();
        return linkRepository.findByTelegramChatId(chatId)
                .map(l -> new ClientIdentity(l.getClientId(), l.getClientUsername(), l.getClientFullName()));
    }

    public ClientIdentity require(Long chatId) {
        return resolve(chatId).orElseThrow(() -> BusinessException.forbidden(
                "Ce compte Telegram n'est pas associé à un client E-Bank. Connectez-vous à l'application web, "
                        + "page « Mes demandes », puis envoyez /link CODE au bot."));
    }
}
