package net.yassine.creditservice.web;

import net.yassine.creditservice.dto.TelegramLinkCodeDTO;
import net.yassine.creditservice.dto.TelegramLinkStatusDTO;
import net.yassine.creditservice.security.ClientIdentity;
import net.yassine.creditservice.services.TelegramLinkService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Used from an authenticated Angular session to associate the client's Telegram account. */
@RestController
@RequestMapping("/api/telegram")
public class TelegramLinkRestController {
    private final TelegramLinkService service;

    public TelegramLinkRestController(TelegramLinkService service) {
        this.service = service;
    }

    @PostMapping("/link-code")
    @ResponseStatus(HttpStatus.CREATED)
    public TelegramLinkCodeDTO newCode(@AuthenticationPrincipal Jwt jwt) {
        return service.createCode(ClientIdentity.fromJwt(jwt));
    }

    @GetMapping("/link")
    public TelegramLinkStatusDTO status(@AuthenticationPrincipal Jwt jwt) {
        return service.status(ClientIdentity.fromJwt(jwt));
    }

    @DeleteMapping("/link")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@AuthenticationPrincipal Jwt jwt) {
        service.unlink(ClientIdentity.fromJwt(jwt));
    }
}
