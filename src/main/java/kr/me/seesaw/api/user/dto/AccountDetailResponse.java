package kr.me.seesaw.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.me.seesaw.core.domain.user.User;
import java.time.LocalDateTime;

@Schema(description = "최고관리자 계정 상세")
public record AccountDetailResponse(String id, String username, String name, String email,
                                    boolean locked, LocalDateTime lockedDate, boolean expired, LocalDateTime expiredDate,
                                    boolean passwordConfigured, boolean passwordExpired, LocalDateTime credentialsExpiredDate, LocalDateTime createdDate) {
    public static AccountDetailResponse from(User user) {
        return new AccountDetailResponse(user.getId(), user.getUsername(), user.getName(),
                user.getEmail().isEmpty() ? null : user.getEmail().toString(),
                !user.isAccountNonLocked(), user.getLockedDate(), !user.isAccountNonExpired(), user.getExpiredDate(),
                user.getPassword() != null && !user.getPassword().isBlank(), !user.isCredentialsNonExpired(), user.getCredentialsExpiredDate(), user.getCreatedDate());
    }
}
