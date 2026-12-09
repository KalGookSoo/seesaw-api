package kr.me.seesaw.framework.web.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.me.seesaw.api.security.application.SystemAdministratorService;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class JwtAuthenticationFilterTest {
    private final JwtTokenProvider tokens = new JwtTokenProvider("12345678901234567890123456789012");
    private final SystemAdministratorService administrators = mock(SystemAdministratorService.class);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokens,
            mock(RequestMappingHandlerMapping.class), new ObjectMapper(), administrators, mock(kr.me.seesaw.api.sign.application.BackofficePasswordService.class), mock(kr.me.seesaw.api.sign.application.WebTokenMembershipService.class), new kr.me.seesaw.framework.context.properties.SeesawApiProperties());

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 회수된_관리자_토큰은_즉시_거부한다() throws Exception {
        String token = tokens.generateTokenInfo("admin", "id", List.of("ROLE_ADMIN")).accessToken();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/env");
        request.setServletPath("/actuator/env");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(administrators).isSystemAdministrator("admin");
    }

    @Test
    void 웹_관리자_토큰은_전역_관리자로_허용하지_않는다() throws Exception {
        String token = tokens.generateTokenInfo("admin", "id", List.of("ROLE_ADMIN"), JwtTokenProvider.Purpose.WEB, "site").accessToken();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/env");
        request.setServletPath("/actuator/env");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(401);
        verifyNoInteractions(administrators);
    }
}
