package kr.me.seesaw.api.sign.presentation;

import kr.me.seesaw.api.security.dto.AuthenticatedUserResponse;
import kr.me.seesaw.api.sign.AuthenticationService;
import kr.me.seesaw.api.sign.application.BackofficePasswordService;
import kr.me.seesaw.api.site.SiteService;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class BackofficeProfileTest {
    @Test
    void 현재_인증된_계정의_패스워드_만료일을_반환한다() {
        AuthenticationService authentication = mock(AuthenticationService.class);
        BackofficePasswordService passwords = mock(BackofficePasswordService.class);
        Authentication principal = mock(Authentication.class);
        var controller = new BackofficeSignApiController(authentication, passwords, mock(JwtTokenProvider.class), mock(SiteService.class));
        var user = new AuthenticatedUserResponse("id", "member", null, List.of());
        var expiration = LocalDateTime.of(2027, 1, 7, 12, 0);
        when(principal.getName()).thenReturn("member");
        when(authentication.getCurrentUser()).thenReturn(user);
        when(passwords.getCredentialsExpiredDate("member")).thenReturn(expiration);

        var response = controller.me(principal);

        assertThat(response.user()).isEqualTo(user);
        assertThat(response.credentialsExpiredDate()).isEqualTo(expiration);
        assertThat(response.serverTime()).isNotNull();
    }
}
