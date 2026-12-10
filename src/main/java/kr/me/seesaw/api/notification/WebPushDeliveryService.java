package kr.me.seesaw.api.notification;

import kr.me.seesaw.api.notification.event.NotificationCreatedEvent;

public interface WebPushDeliveryService {

    /** 수신자의 웹 푸시 수신 설정이 켜져 있으면 활성 구독 기기로 알림을 보낸다. */
    void deliver(NotificationCreatedEvent event);

}
