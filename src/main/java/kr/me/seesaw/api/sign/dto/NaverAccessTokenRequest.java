package kr.me.seesaw.api.sign.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

@Builder
public record NaverAccessTokenRequest(
        @NotBlank String accessToken,
        @NotBlank String siteId
) {
    @Override
    public String toString() {
        return "NaverAccessTokenRequest[accessToken=[REDACTED], siteId=" + siteId + "]";
    }
}
