package kr.me.seesaw.api.sign.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

@Builder
@Schema(description = "본인 패스워드 만료일 연장 요청")
public record ExtendPasswordExpiryRequest(@NotBlank String currentPassword) {
    @Override
    public String toString() { return "ExtendPasswordExpiryRequest[REDACTED]"; }
}
