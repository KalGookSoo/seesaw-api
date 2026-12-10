package kr.me.seesaw.api.notification;

import kr.me.seesaw.api.notification.dto.CreateWebPushSubscriptionRequest;
import kr.me.seesaw.api.notification.dto.DeleteWebPushSubscriptionRequest;

public interface WebPushSubscriptionService {

    void subscribe(String username, CreateWebPushSubscriptionRequest request, String userAgent);

    void unsubscribe(String username, DeleteWebPushSubscriptionRequest request);

}
