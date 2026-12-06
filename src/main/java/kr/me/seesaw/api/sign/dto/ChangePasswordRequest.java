package kr.me.seesaw.api.sign.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "본인 패스워드 변경 요청")
public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank String newPassword) {
    @Override
    public String toString() {
        return "ChangePasswordRequest[REDACTED]";
    }
}
