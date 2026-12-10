package kr.me.seesaw.api.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import lombok.Builder;

@Schema(description = "웹 푸시 구독 해제 요청")
@Builder
public record DeleteWebPushSubscriptionRequest(
        @Schema(description = "사이트 식별자")
        @NotBlank
        @Pattern(regexp = PatternMatcher.UUID_V4)
        String siteId,

        @Schema(description = "PushSubscription endpoint")
        @NotBlank
        String endpoint
) {
}
