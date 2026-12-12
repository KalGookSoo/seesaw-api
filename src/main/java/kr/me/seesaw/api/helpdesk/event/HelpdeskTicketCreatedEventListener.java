package kr.me.seesaw.api.helpdesk.event;

import kr.me.seesaw.api.notification.MailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 접수가 커밋된 뒤 운영 메일함에 알린다. 메일이 실패해도 접수 내역은 남는다. */
@Slf4j
@RequiredArgsConstructor
@Component
public class HelpdeskTicketCreatedEventListener {

    private final MailService mailService;
    private final MailProperties properties;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onHelpdeskTicketCreated(HelpdeskTicketCreatedEvent event) {
        try {
            mailService.send(event.replyEmail(), new String[]{properties.getUsername()}, event.subject(), event.viewName(), event.values());
        } catch (RuntimeException e) {
            log.error("문의·신고 알림 메일 발송 실패: ticketId={}", event.ticketId(), e);
        }
    }

}
