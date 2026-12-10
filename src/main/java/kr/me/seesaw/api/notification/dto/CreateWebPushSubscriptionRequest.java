package kr.me.seesaw.api.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import lombok.Builder;

@Schema(description = "웹 푸시 구독 등록 요청")
@Builder
public record CreateWebPushSubscriptionRequest(
        @Schema(description = "사이트 식별자")
        @NotBlank
        @Pattern(regexp = PatternMatcher.UUID_V4)
        String siteId,

        @Schema(description = "PushSubscription endpoint", example = "https://fcm.googleapis.com/fcm/send/...")
        @NotBlank
        @Size(max = 512)
        @Pattern(regexp = "^https://.+")
        String endpoint,

        @Schema(description = "PushSubscription keys")
        @Valid
        @NotNull
        Keys keys
) {

    @Schema(description = "PushSubscription keys")
    @Builder
    public record Keys(
            @Schema(description = "PushSubscription keys.p256dh")
            @NotBlank
            @Size(max = 256)
            String p256dh,

            @Schema(description = "PushSubscription keys.auth")
            @NotBlank
            @Size(max = 128)
            String auth
    ) {
    }

}
