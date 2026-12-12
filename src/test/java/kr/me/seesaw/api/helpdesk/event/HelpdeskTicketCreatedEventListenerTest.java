package kr.me.seesaw.api.helpdesk.event;

import kr.me.seesaw.api.notification.MailService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.mail.MailProperties;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class HelpdeskTicketCreatedEventListenerTest {

    private final MailService mailService = mock(MailService.class);
    private final HelpdeskTicketCreatedEvent event = new HelpdeskTicketCreatedEvent("id", "user@test.local", "[문의][사이트] 제목", "mail/send_to_helpdesk", Map.of("title", "제목"));

    @Test
    void 운영_메일함으로_보내고_회신_주소는_작성자로_한다() {
        listener().onHelpdeskTicketCreated(event);

        verify(mailService).send("user@test.local", new String[]{"ops@test.local"}, event.subject(), event.viewName(), event.values());
    }

    @Test
    void 메일이_실패해도_예외를_밖으로_던지지_않는다() {
        doThrow(new IllegalStateException("smtp")).when(mailService).send(any(), any(), any(), eq("mail/send_to_helpdesk"), any());

        assertThatCode(() -> listener().onHelpdeskTicketCreated(event)).doesNotThrowAnyException();
    }

    private HelpdeskTicketCreatedEventListener listener() {
        MailProperties properties = new MailProperties();
        properties.setUsername("ops@test.local");
        return new HelpdeskTicketCreatedEventListener(mailService, properties);
    }

}
