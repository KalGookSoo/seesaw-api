package kr.me.seesaw.api.notification.application;

import kr.me.seesaw.api.notification.WebPushSubscriptionService;
import kr.me.seesaw.api.notification.dto.CreateWebPushSubscriptionRequest;
import kr.me.seesaw.api.notification.dto.DeleteWebPushSubscriptionRequest;
import kr.me.seesaw.core.domain.notification.WebPushSubscription;
import kr.me.seesaw.core.domain.notification.WebPushSubscriptionRepository;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.core.domain.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;

@Transactional
@RequiredArgsConstructor
@Service
public class DefaultWebPushSubscriptionService implements WebPushSubscriptionService {

    private static final int USER_AGENT_MAX_LENGTH = 512;

    private final WebPushSubscriptionRepository webPushSubscriptionRepository;

    private final SiteRepository siteRepository;

    private final UserRepository userRepository;

    @Override
    public void subscribe(String username, CreateWebPushSubscriptionRequest request, String userAgent) {
        Site site = siteRepository.findById(request.siteId())
                .orElseThrow(() -> new NoSuchElementException("사이트를 찾을 수 없습니다: " + request.siteId()));
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("계정을 찾을 수 없습니다: " + username));
        // 같은 기기(endpoint)를 다른 계정이 쓰던 경우에도 현재 로그인한 계정으로 옮긴다.
        WebPushSubscription subscription = webPushSubscriptionRepository.findByEndpoint(request.endpoint())
                .orElseGet(WebPushSubscription::new);
        subscription.update(site, user, request.endpoint(), request.keys().p256dh(), request.keys().auth(),
                truncate(userAgent));
        webPushSubscriptionRepository.save(subscription);
    }

    @Override
    public void unsubscribe(String username, DeleteWebPushSubscriptionRequest request) {
        webPushSubscriptionRepository.findBySiteIdAndUserUsernameAndEndpoint(request.siteId(), username, request.endpoint())
                .ifPresent(subscription -> {
                    subscription.disable();
                    webPushSubscriptionRepository.save(subscription);
                });
    }

    private String truncate(String userAgent) {
        if (userAgent == null || userAgent.length() <= USER_AGENT_MAX_LENGTH) {
            return userAgent;
        }
        return userAgent.substring(0, USER_AGENT_MAX_LENGTH);
    }

}
