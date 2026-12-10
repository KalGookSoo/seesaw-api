package kr.me.seesaw.api.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "VAPID 공개 키 응답")
public record VapidPublicKeyResponse(
        @Schema(description = "VAPID 공개 키(base64url)")
        String publicKey
) {
}
