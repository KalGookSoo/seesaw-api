package kr.me.seesaw.api.notification.event;

import kr.me.seesaw.api.notification.WebPushDeliveryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 알림 저장이 커밋된 뒤 요청 스레드를 막지 않고 웹 푸시를 보낸다. */
@Slf4j
@RequiredArgsConstructor
@Component
public class NotificationCreatedEventListener {

    private final WebPushDeliveryService webPushDeliveryService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onNotificationCreated(NotificationCreatedEvent event) {
        try {
            webPushDeliveryService.deliver(event);
        } catch (RuntimeException e) {
            log.warn("웹 푸시 처리 실패: notificationId={}", event.notificationId(), e);
        }
    }

}
