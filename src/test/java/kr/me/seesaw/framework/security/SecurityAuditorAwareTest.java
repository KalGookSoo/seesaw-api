package kr.me.seesaw.framework.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 감사 필드 작성자가 null로 남지 않음(#213) */
class SecurityAuditorAwareTest {

    private final SecurityAuditorAware auditorAware = new SecurityAuditorAware();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 인증_정보가_없으면_익명_사용자로_기록한다() {
        SecurityContextHolder.clearContext();

        assertEquals("anonymousUser", auditorAware.getCurrentAuditor().orElseThrow());
    }

    @Test
    void 익명_요청은_익명_사용자로_기록한다() {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("key", "anonymousUser",
                AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

        assertEquals("anonymousUser", auditorAware.getCurrentAuditor().orElseThrow());
    }

    @Test
    void 로그인_사용자는_계정명으로_기록한다() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("user", null, List.of()));

        assertEquals("user", auditorAware.getCurrentAuditor().orElseThrow());
    }

}
