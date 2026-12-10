package kr.me.seesaw.api.notification.application;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.api.notification.WebPushDeliveryService;
import kr.me.seesaw.api.notification.event.NotificationCreatedEvent;
import kr.me.seesaw.core.domain.notification.NotificationPreference;
import kr.me.seesaw.core.domain.notification.NotificationType;
import kr.me.seesaw.core.domain.notification.WebPushSubscription;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 알림 생성 후 수신 설정·구독 기기에 따른 웹 푸시 발송 */
@ActiveProfiles("test")
@Import(TestDataInitializerConfig.class)
@SpringBootTest
@Transactional
class WebPushDeliveryTest {
    @Autowired EntityManager em;
    @Autowired WebPushDeliveryService deliveryService;
    @MockitoBean WebPushSender sender;

    private Site site;
    private User user;
    private WebPushSubscription subscription;

    @BeforeEach
    void setUp() throws Exception {
        site = em.createQuery("select s from Site s where s.domainName='test1.local'", Site.class).getSingleResult();
        user = em.createQuery("select u from User u where u.username='user'", User.class).getSingleResult();
        subscription = new WebPushSubscription(site, user, "https://push.test.local/send/1", "p256dh", "auth", "test");
        em.persist(subscription);
        em.flush();
        when(sender.isConfigured()).thenReturn(true);
        when(sender.send(anyString(), anyString(), anyString(), anyString())).thenReturn(201);
    }

    @Test
    void 웹_푸시_수신을_켠_사용자의_활성_기기로_보낸다() throws Exception {
        preference(NotificationType.REPLY_CREATED, true);

        deliveryService.deliver(event(NotificationType.REPLY_CREATED));

        verify(sender).send(eq("https://push.test.local/send/1"), eq("p256dh"), eq("auth"), contains("/articles/a1"));
        assertNotNull(subscription.getLastUsedAt());
    }

    @Test
    void 수신_설정이_없거나_꺼져_있으면_보내지_않는다() throws Exception {
        deliveryService.deliver(event(NotificationType.ARTICLE_CREATED));
        preference(NotificationType.REPLY_CREATED, false);
        deliveryService.deliver(event(NotificationType.REPLY_CREATED));

        verify(sender, never()).send(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void 만료된_구독은_비활성화한다() throws Exception {
        preference(NotificationType.REPLY_CREATED, true);
        when(sender.send(anyString(), anyString(), anyString(), anyString())).thenReturn(410);

        deliveryService.deliver(event(NotificationType.REPLY_CREATED));

        assertFalse(subscription.isEnabled());
    }

    @Test
    void 일시적인_실패는_구독을_유지한다() throws Exception {
        preference(NotificationType.REPLY_CREATED, true);
        when(sender.send(anyString(), anyString(), anyString(), anyString())).thenReturn(500);

        deliveryService.deliver(event(NotificationType.REPLY_CREATED));

        assertTrue(subscription.isEnabled());
    }

    private void preference(NotificationType type, boolean webPushEnabled) {
        NotificationPreference preference = new NotificationPreference();
        preference.setSite(site);
        preference.setUser(user);
        preference.setType(type);
        preference.setWebPushEnabled(webPushEnabled);
        em.persist(preference);
        em.flush();
    }

    private NotificationCreatedEvent event(NotificationType type) {
        return new NotificationCreatedEvent("n1", site.getId(), user.getUsername(), type, "제목", "내용", "/articles/a1");
    }
}
