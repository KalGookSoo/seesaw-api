package kr.me.seesaw.api.notification.presentation;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.me.seesaw.api.notification.WebPushSubscriptionService;
import kr.me.seesaw.api.notification.application.WebPushSender;
import kr.me.seesaw.api.notification.dto.CreateWebPushSubscriptionRequest;
import kr.me.seesaw.api.notification.dto.DeleteWebPushSubscriptionRequest;
import kr.me.seesaw.api.notification.dto.VapidPublicKeyResponse;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "웹 푸시")
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/push")
public class WebPushApiController {

    private final WebPushSubscriptionService webPushSubscriptionService;

    private final WebPushSender webPushSender;

    private final PrincipalProvider principalProvider;

    @Operation(summary = "VAPID 공개 키 조회", description = "VAPID 설정이 없으면 503을 반환합니다.")
    @GetMapping("/vapid-public-key")
    public ResponseEntity<VapidPublicKeyResponse> getVapidPublicKey() {
        return webPushSender.getPublicKey()
                .map(publicKey -> ResponseEntity.ok(new VapidPublicKeyResponse(publicKey)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build());
    }

    @Operation(summary = "웹 푸시 구독 등록")
    @PreAuthorize("isAuthenticated() and @siteAuthorizationService.hasRoleForSite(#request.siteId())")
    @PostMapping("/subscriptions")
    public ResponseEntity<Void> subscribe(
            @Valid @RequestBody CreateWebPushSubscriptionRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent
    ) {
        webPushSubscriptionService.subscribe(getUsername(), request, userAgent);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "웹 푸시 구독 해제")
    @PreAuthorize("isAuthenticated() and @siteAuthorizationService.hasRoleForSite(#request.siteId())")
    @DeleteMapping("/subscriptions")
    public ResponseEntity<Void> unsubscribe(@Valid @RequestBody DeleteWebPushSubscriptionRequest request) {
        webPushSubscriptionService.unsubscribe(getUsername(), request);
        return ResponseEntity.noContent().build();
    }

    private String getUsername() {
        return principalProvider.getAuthentication().getName();
    }

}
