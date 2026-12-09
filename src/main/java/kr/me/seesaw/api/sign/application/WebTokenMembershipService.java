package kr.me.seesaw.api.sign.application;

import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.core.domain.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 웹 토큰은 발급된 사이트의 회원 자격이 있는 동안만 유효하다.
 * 사이트를 탈퇴하면 역할 매핑이 사라지므로 기존 액세스·리프레시 토큰이 모두 거부되고,
 * 다시 로그인해 재가입하면 새 토큰이 정상 동작한다.
 */
@Service
@RequiredArgsConstructor
public class WebTokenMembershipService {
    private final UserRepository users;
    private final RoleMappingRepository roleMappings;

    @Transactional(readOnly = true)
    public void validate(String username, String siteId) {
        boolean member = siteId != null && users.findByUsername(username)
                .map(user -> !roleMappings.findAllByUserIdAndSiteId(user.getId(), siteId).isEmpty())
                .orElse(false);
        if (!member) throw new BadCredentialsException("인증이 만료되었습니다.");
    }
}
