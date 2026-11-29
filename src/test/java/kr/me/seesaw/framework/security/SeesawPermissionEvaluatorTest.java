package kr.me.seesaw.framework.security;

import kr.me.seesaw.api.role.RoleService;
import org.junit.jupiter.api.Test;
import org.springframework.security.acls.domain.BasePermission;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SeesawPermissionEvaluatorTest {
    @Test
    void 역할_조회_오류는_두_권한_검사에서_거부로_처리한다() {
        RoleService roles = mock(RoleService.class);
        when(roles.getRole("ROLE_USER")).thenThrow(new IllegalStateException("조회 실패"));
        var evaluator = new SeesawPermissionEvaluator(roles);
        var authentication = new UsernamePasswordAuthenticationToken("user", null,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));

        assertFalse(evaluator.hasPermission(authentication, new Object(), BasePermission.READ));
        assertFalse(evaluator.hasPermission(authentication, "category-id", "Category", BasePermission.READ));
    }
}
