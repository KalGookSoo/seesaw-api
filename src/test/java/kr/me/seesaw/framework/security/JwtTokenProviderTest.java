package kr.me.seesaw.framework.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenProviderTest {
    private static final String SECRET = "12345678901234567890123456789012";
    private final JwtTokenProvider provider = new JwtTokenProvider(SECRET);

    @Test
    void 웹_토큰은_용도와_사이트를_유지하고_토큰_종류를_검증한다() {
        var token = provider.generateTokenInfo("user", "id", List.of("ROLE_USER"), JwtTokenProvider.Purpose.WEB, "site-a");
        assertThat(provider.validateRefreshToken(token.refreshToken()))
                .isEqualTo(new JwtTokenProvider.RefreshContext("user", JwtTokenProvider.Purpose.WEB, "site-a", null));
        assertThat(provider.validateTokenAndGetAuthentication(token.accessToken()).getAuthorities())
                .extracting("authority").contains("ROLE_USER", "TOKEN_PURPOSE_WEB");
        assertThat(provider.validateTokenAndGetAuthentication(token.accessToken()).getDetails()).isEqualTo("site-a");
        assertThatThrownBy(() -> provider.validateRefreshToken(token.accessToken())).isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> provider.validateTokenAndGetAuthentication(token.refreshToken())).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void 이전_형식의_토큰은_거부한다() {
        String legacy = Jwts.builder().setSubject("user")
                .claim("authorities", List.of("ROLE_USER"))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256).compact();
        assertThatThrownBy(() -> provider.validateTokenAndGetAuthentication(legacy)).isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> provider.validateRefreshToken(legacy)).isInstanceOf(BadCredentialsException.class);
    }
}
