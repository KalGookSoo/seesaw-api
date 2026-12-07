package kr.me.seesaw.api.sign.presentation;

import kr.me.seesaw.api.security.dto.JsonWebToken;
import kr.me.seesaw.api.sign.AuthenticationService;
import kr.me.seesaw.api.sign.application.BackofficePasswordService;
import kr.me.seesaw.api.sign.dto.SignInRequest;
import kr.me.seesaw.api.site.SiteService;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class BackofficePasswordRecommendationTest {
    @Test
    void 서명된_토큰의_만료일로_변경_권고_여부를_반환한다() {
        AuthenticationService authentication = mock(AuthenticationService.class);
        JwtTokenProvider tokens = mock(JwtTokenProvider.class);
        var controller = new BackofficeSignApiController(authentication, mock(BackofficePasswordService.class), tokens, mock(SiteService.class));
        var request = new SignInRequest("user", "password");
        when(authentication.authenticateBackoffice(request)).thenReturn(new JsonWebToken("access", "refresh", 3600000));
        when(tokens.getPasswordExpiresAt("access")).thenReturn(LocalDateTime.now().plusDays(10), LocalDateTime.now().plusMonths(2), null);

        for (String expected : new String[]{"true", "false", "false"}) {
            var response = new MockHttpServletResponse();
            controller.signIn("backoffice", request, response);
            assertThat(response.getHeader("X-Password-Change-Recommended")).isEqualTo(expected);
        }
    }
}
