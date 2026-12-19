package net.yassine.creditservice.repositories;

import net.yassine.creditservice.entities.TelegramLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TelegramLinkRepository extends JpaRepository<TelegramLink, Long> {
    Optional<TelegramLink> findByTelegramChatId(Long chatId);

    Optional<TelegramLink> findByClientId(String clientId);
}
