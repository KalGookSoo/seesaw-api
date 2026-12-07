package kr.me.seesaw.api.sign.presentation;

import jakarta.servlet.http.HttpServletResponse;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import kr.me.seesaw.api.sign.dto.ExtendPasswordExpiryRequest;
import jakarta.validation.Valid;
import kr.me.seesaw.api.security.dto.AuthenticatedUserResponse;
import kr.me.seesaw.api.security.dto.JsonWebToken;
import kr.me.seesaw.api.sign.AuthenticationService;
import kr.me.seesaw.api.sign.application.BackofficePasswordService;
import kr.me.seesaw.api.sign.dto.SignInRequest;
import kr.me.seesaw.api.site.SiteService;
import kr.me.seesaw.api.site.dto.SiteResponse;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import kr.me.seesaw.framework.web.filter.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/backoffice")
public class BackofficeSignApiController {
    private final AuthenticationService authentication;
    private final BackofficePasswordService passwords;
    private final JwtTokenProvider tokens;
    private final SiteService sites;

    @PostMapping("/sign-in")
    public ResponseEntity<Void> signIn(@RequestHeader("X-Seesaw-Client") String client, @Valid @RequestBody SignInRequest request, HttpServletResponse response) {
        requireClient(client);
        JsonWebToken token = authentication.authenticateBackoffice(request);
        setCookies(response, token);
        LocalDateTime expiration = tokens.getPasswordExpiresAt(token.accessToken());
        response.setHeader("X-Password-Expired", Boolean.toString(expiration != null && !expiration.isAfter(LocalDateTime.now())));
        response.setHeader("X-Password-Change-Recommended", Boolean.toString(expiration != null && !expiration.isAfter(LocalDateTime.now().plusMonths(1))));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/token/refresh")
    public ResponseEntity<Void> refresh(@RequestHeader("X-Seesaw-Client") String client, @CookieValue(value = JwtAuthenticationFilter.BACKOFFICE_REFRESH_COOKIE_NAME, required = false) String refresh, HttpServletResponse response) {
        requireClient(client);
        if (refresh == null || tokens.validateRefreshToken(refresh).purpose() != JwtTokenProvider.Purpose.BACKOFFICE) throw new BadCredentialsException("인증이 만료되었습니다.");
        setCookies(response, authentication.refreshToken(refresh));
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("isAuthenticated() and hasAuthority('TOKEN_PURPOSE_BACKOFFICE')")
    @GetMapping("/me")
    public AuthenticatedUserResponse me() { return authentication.getCurrentUser(); }

    @PreAuthorize("isAuthenticated() and hasAuthority('TOKEN_PURPOSE_BACKOFFICE')")
    @GetMapping("/sites")
    public List<SiteResponse> sites(Authentication currentAuthentication) {
        return sites.getManageableSites(currentAuthentication.getName());
    }

    @PreAuthorize("isAuthenticated() and hasAuthority('TOKEN_PURPOSE_BACKOFFICE')")
    @PostMapping("/password-expiration/extend")
    @Operation(summary = "본인 패스워드 만료일 연장")
    public ResponseEntity<Void> extendOwnPasswordExpiry(@RequestHeader("X-Seesaw-Client") String client,
            @Valid @RequestBody ExtendPasswordExpiryRequest request, Authentication currentAuthentication,
            HttpServletRequest servletRequest, HttpServletResponse response) {
        requireClient(client);
        Long version = (Long) servletRequest.getAttribute(JwtAuthenticationFilter.BACKOFFICE_VERSION_ATTRIBUTE);
        if (version == null) throw new BadCredentialsException("인증이 만료되었습니다.");
        passwords.extendOwnPasswordExpiry(currentAuthentication.getName(), version, request.currentPassword());
        clearCookies(response);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sign-out")
    public ResponseEntity<Void> signOut(@RequestHeader("X-Seesaw-Client") String client, @CookieValue(value = JwtAuthenticationFilter.BACKOFFICE_REFRESH_COOKIE_NAME, required = false) String refresh, HttpServletResponse response) {
        requireClient(client);
        if (refresh == null) throw new BadCredentialsException("인증이 만료되었습니다.");
        passwords.signOut(refresh);
        clearCookies(response);
        return ResponseEntity.noContent().build();
    }

    private void requireClient(String client) {
        if (!"backoffice".equals(client)) throw new BadCredentialsException("요청이 올바르지 않습니다.");
    }
    private void setCookies(HttpServletResponse response, JsonWebToken token) {
        cookie(response, JwtAuthenticationFilter.BACKOFFICE_ACCESS_COOKIE_NAME, token.accessToken(), token.expiresIn() / 1000);
        cookie(response, JwtAuthenticationFilter.BACKOFFICE_REFRESH_COOKIE_NAME, token.refreshToken(), 60L * 60 * 24 * 14);
    }
    private void clearCookies(HttpServletResponse response) {
        cookie(response, JwtAuthenticationFilter.BACKOFFICE_ACCESS_COOKIE_NAME, "", 0);
        cookie(response, JwtAuthenticationFilter.BACKOFFICE_REFRESH_COOKIE_NAME, "", 0);
    }
    private void cookie(HttpServletResponse response, String name, String value, long age) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(name, value).httpOnly(true).secure(true).sameSite("None").path("/").maxAge(age).build().toString());
    }
}
