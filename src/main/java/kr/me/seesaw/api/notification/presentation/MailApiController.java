package kr.me.seesaw.api.notification.presentation;

import jakarta.validation.Valid;
import kr.me.seesaw.api.helpdesk.HelpdeskTicketService;
import kr.me.seesaw.api.helpdesk.dto.CreateHelpdeskTicketRequest;
import kr.me.seesaw.api.notification.dto.SendMailRequest;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicketType;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

/**
 * 일반 글자만 보내는 이전 웹앱용 접수 주소. 새 화면은 {@code /api/helpdesk-tickets}를 쓴다.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/mail")
public class MailApiController {

    private final HelpdeskTicketService helpdeskTicketService;

    @PreAuthorize("isAuthenticated() and @siteAuthorizationService.hasRoleForSite(#command.siteId)")
    @PostMapping("/send-to-report")
    public ResponseEntity<Void> sendToReport(@Valid @RequestBody SendMailRequest command) {
        helpdeskTicketService.create(toTicket(command, HelpdeskTicketType.REPORT));
        return ResponseEntity.ok().build();
    }

    @PreAuthorize("isAuthenticated() and @siteAuthorizationService.hasRoleForSite(#command.siteId)")
    @PostMapping("/send-to-helpdesk")
    public ResponseEntity<Void> sendToHelpdesk(@Valid @RequestBody SendMailRequest command) {
        helpdeskTicketService.create(toTicket(command, HelpdeskTicketType.INQUIRY));
        return ResponseEntity.ok().build();
    }

    private CreateHelpdeskTicketRequest toTicket(SendMailRequest command, HelpdeskTicketType type) {
        String content = HtmlUtils.htmlEscape(command.content()).replaceAll("\\R", "<br>");
        return CreateHelpdeskTicketRequest.builder()
                .siteId(command.siteId())
                .type(type)
                .title(command.title())
                .content("<p>" + content + "</p>")
                .build();
    }

}
