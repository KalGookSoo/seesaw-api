package kr.me.seesaw.api.category.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

public record CategoryAccessSettings(
        @NotNull Boolean userRead,
        @NotNull Boolean userCreate,
        @NotNull Boolean anonymousRead
) {
    @JsonIgnore
    @AssertTrue(message = "비로그인 읽기를 허용하려면 일반 사용자 읽기도 허용해야 합니다.")
    public boolean isConsistent() {
        return !Boolean.TRUE.equals(anonymousRead) || Boolean.TRUE.equals(userRead);
    }
}
