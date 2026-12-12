package kr.me.seesaw.api.notification.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.api.helpdesk.event.HelpdeskTicketCreatedEvent;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicket;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicketType;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@RecordApplicationEvents
@Transactional
class MailAuthenticationTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;
    @Autowired ApplicationEvents events;

    @Test void jwt_사용자의_신고와_문의는_계정_이메일을_사용한다() throws Exception {
        User user = em.createQuery("select u from User u where u.username = 'user'", User.class).getSingleResult();
        em.persist(new kr.me.seesaw.core.domain.token.BackofficeTokenState(user.getId()));
        em.flush();
        Site site = em.createQuery("select s from Site s where s.domainName = 'test1.local'", Site.class).getSingleResult();
        String token = tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of("ROLE_USER")).accessToken();
        String body = "{\"siteId\":\"" + site.getId() + "\",\"title\":\"테스트\",\"content\":\"내용\"}";
        for (String action : List.of("send-to-report", "send-to-helpdesk")) {
            mvc.perform(post("/api/mail/" + action).header("Authorization", "Bearer " + token).header("Accept-Language", "ko")
                    .contentType("application/json").content(body)).andExpect(status().isOk());
        }
        assertThat(events.stream(HelpdeskTicketCreatedEvent.class)).extracting(HelpdeskTicketCreatedEvent::replyEmail, HelpdeskTicketCreatedEvent::viewName)
                .containsExactly(tuple("user@test.local", "mail/send_to_report"), tuple("user@test.local", "mail/send_to_helpdesk"));
        assertThat(em.createQuery("select t from HelpdeskTicket t where t.siteId = :siteId", HelpdeskTicket.class).setParameter("siteId", site.getId()).getResultList())
                .extracting(HelpdeskTicket::getType, HelpdeskTicket::getContent)
                .containsExactlyInAnyOrder(tuple(HelpdeskTicketType.REPORT, "<p>내용</p>"), tuple(HelpdeskTicketType.INQUIRY, "<p>내용</p>"));
    }
}
