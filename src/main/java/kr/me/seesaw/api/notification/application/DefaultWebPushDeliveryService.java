package kr.me.seesaw.api.notification.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.me.seesaw.api.notification.WebPushDeliveryService;
import kr.me.seesaw.api.notification.event.NotificationCreatedEvent;
import kr.me.seesaw.core.domain.notification.NotificationPreference;
import kr.me.seesaw.core.domain.notification.NotificationPreferenceRepository;
import kr.me.seesaw.core.domain.notification.WebPushSubscription;
import kr.me.seesaw.core.domain.notification.WebPushSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Transactional
@RequiredArgsConstructor
@Service
public class DefaultWebPushDeliveryService implements WebPushDeliveryService {

    private final NotificationPreferenceRepository preferenceRepository;

    private final WebPushSubscriptionRepository webPushSubscriptionRepository;

    private final WebPushSender webPushSender;

    private final ObjectMapper objectMapper;

    @Override
    public void deliver(NotificationCreatedEvent event) {
        if (!webPushSender.isConfigured()) {
            return;
        }
        boolean webPushEnabled = preferenceRepository
                .findBySiteIdAndUserUsernameAndType(event.siteId(), event.recipientUsername(), event.type())
                .map(NotificationPreference::isWebPushEnabled)
                .orElse(false);
        if (!webPushEnabled) {
            return;
        }
        List<WebPushSubscription> subscriptions = webPushSubscriptionRepository
                .findAllBySiteIdAndUserUsernameAndEnabledTrue(event.siteId(), event.recipientUsername());
        if (subscriptions.isEmpty()) {
            return;
        }
        String payload = toPayload(event);
        for (WebPushSubscription subscription : subscriptions) {
            send(event.notificationId(), subscription, payload);
        }
    }

    private void send(String notificationId, WebPushSubscription subscription, String payload) {
        try {
            int status = webPushSender.send(subscription.getEndpoint(), subscription.getP256dh(), subscription.getAuth(), payload);
            if (status >= 200 && status < 300) {
                subscription.markUsed();
            } else if (status == 404 || status == 410) {
                // 만료·해지된 구독은 다시 보내지 않도록 비활성화한다.
                subscription.disable();
            } else {
                log.warn("웹 푸시 발송 실패: notificationId={}, subscriptionId={}, status={}", notificationId, subscription.getId(), status);
                return;
            }
            webPushSubscriptionRepository.save(subscription);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("웹 푸시 발송 중단: notificationId={}, subscriptionId={}", notificationId, subscription.getId());
        } catch (IOException | RuntimeException e) {
            log.warn("웹 푸시 발송 오류: notificationId={}, subscriptionId={}, error={}", notificationId, subscription.getId(), e.toString());
        }
    }

    private String toPayload(NotificationCreatedEvent event) {
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("title", event.title());
        payload.put("body", event.message());
        payload.put("url", event.targetUrl() == null ? "/" : event.targetUrl());
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

}
