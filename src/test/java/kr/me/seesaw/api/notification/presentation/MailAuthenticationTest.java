package kr.me.seesaw.api.notification.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.api.notification.MailService;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@Transactional
class MailAuthenticationTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;
    @MockitoBean MailService mailService;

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
        verify(mailService, org.mockito.Mockito.times(2)).send(eq("user@test.local"), any(), anyString(), anyString(), anyMap());
    }
}
