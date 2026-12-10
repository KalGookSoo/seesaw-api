package kr.me.seesaw.api.notification.presentation;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.notification.WebPushSubscription;
import kr.me.seesaw.core.domain.notification.WebPushSubscriptionRepository;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 웹앱의 웹 푸시 구독 경로(/api/push) */
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@Transactional
class WebPushApiTest {
    private static final String ENDPOINT = "https://push.test.local/send/abc";

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider tokens;
    @Autowired WebPushSubscriptionRepository subscriptions;

    private Site site;
    private String token;

    @BeforeEach
    void setUp() {
        User user = em.createQuery("select u from User u where u.username = 'user'", User.class).getSingleResult();
        em.persist(new kr.me.seesaw.core.domain.token.BackofficeTokenState(user.getId()));
        em.flush();
        site = em.createQuery("select s from Site s where s.domainName = 'test1.local'", Site.class).getSingleResult();
        token = tokens.generateTokenInfo(user.getUsername(), user.getId(), List.of("ROLE_USER")).accessToken();
    }

    @Test
    void VAPID_설정이_없으면_공개_키_조회는_503이다() throws Exception {
        mvc.perform(get("/api/push/vapid-public-key")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void 로그인_사용자의_구독을_등록하고_해제한다() throws Exception {
        String body = "{\"siteId\":\"%s\",\"endpoint\":\"%s\",\"keys\":{\"p256dh\":\"p256dh\",\"auth\":\"auth\"}}"
                .formatted(site.getId(), ENDPOINT);
        mvc.perform(post("/api/push/subscriptions").header("Authorization", "Bearer " + token)
                .header("User-Agent", "JUnit").contentType("application/json").content(body))
                .andExpect(status().isNoContent());

        WebPushSubscription saved = subscriptions.findByEndpoint(ENDPOINT).orElseThrow();
        assertTrue(saved.isEnabled());
        assertEquals("user", saved.getUser().getUsername());
        assertEquals("JUnit", saved.getUserAgent());

        mvc.perform(delete("/api/push/subscriptions").header("Authorization", "Bearer " + token)
                .contentType("application/json").content("{\"siteId\":\"%s\",\"endpoint\":\"%s\"}".formatted(site.getId(), ENDPOINT)))
                .andExpect(status().isNoContent());
        assertFalse(subscriptions.findByEndpoint(ENDPOINT).orElseThrow().isEnabled());
    }

    @Test
    void 비로그인_구독_등록은_거부한다() throws Exception {
        String body = "{\"siteId\":\"%s\",\"endpoint\":\"%s\",\"keys\":{\"p256dh\":\"p256dh\",\"auth\":\"auth\"}}"
                .formatted(site.getId(), ENDPOINT);
        mvc.perform(post("/api/push/subscriptions").contentType("application/json").content(body))
                .andExpect(status().is4xxClientError());
        assertTrue(subscriptions.findByEndpoint(ENDPOINT).isEmpty());
    }
}
