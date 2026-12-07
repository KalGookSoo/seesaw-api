package kr.me.seesaw.api.user.dto;

import kr.me.seesaw.core.domain.user.User;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "최고관리자 계정 목록 항목")
public record AccountListResponse(String id, String username, String name, String email,
                                  boolean locked, boolean expired, boolean passwordConfigured,
                                  LocalDateTime credentialsExpiredDate, LocalDateTime createdDate) {
    public static AccountListResponse from(User user) {
        return new AccountListResponse(user.getId(), user.getUsername(), user.getName(),
                user.getEmail().isEmpty() ? null : user.getEmail().toString(),
                !user.isAccountNonLocked(), !user.isAccountNonExpired(), user.getPassword() != null,
                user.getCredentialsExpiredDate(), user.getCreatedDate());
    }
}
