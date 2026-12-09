package kr.me.seesaw.framework.web.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.me.seesaw.api.sign.application.BackofficePasswordService;
import kr.me.seesaw.api.sign.application.WebTokenMembershipService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.me.seesaw.framework.security.JwtTokenProvider;
import kr.me.seesaw.framework.security.ResolveOptionalJwt;
import kr.me.seesaw.framework.context.properties.SeesawApiProperties;
import kr.me.seesaw.api.security.application.SystemAdministratorService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.access.annotation.Secured;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final Logger logger = LoggerFactory.getLogger(getClass());

    public static final String BACKOFFICE_VERSION_ATTRIBUTE = "seesaw.backofficeTokenVersion";

    public static final String ACCESS_TOKEN_COOKIE_NAME = "SEESAW_ACCESS_TOKEN";

    public static final String BACKOFFICE_ACCESS_COOKIE_NAME = "SEESAW_BACKOFFICE_ACCESS_TOKEN";

    public static final String BACKOFFICE_REFRESH_COOKIE_NAME = "SEESAW_BACKOFFICE_REFRESH_TOKEN";

    public static final String REFRESH_TOKEN_COOKIE_NAME = "SEESAW_REFRESH_TOKEN";

    private final JwtTokenProvider jwtTokenProvider;

    private final RequestMappingHandlerMapping requestMappingHandlerMapping;

    private final ObjectMapper objectMapper;

    private final SystemAdministratorService systemAdministratorService;

    private final BackofficePasswordService backofficePasswordService;

    private final WebTokenMembershipService webTokenMembershipService;
    private final SeesawApiProperties seesawApiProperties;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        String token = resolveToken(request);

        if (token != null) {
            try {
                logger.debug("JWT 인증 시도");
                Authentication authentication = jwtTokenProvider.validateTokenAndGetAuthentication(token);
                boolean admin = authentication.getAuthorities().stream()
                        .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
                boolean backoffice = authentication.getAuthorities().stream()
                        .anyMatch(authority -> JwtTokenProvider.BACKOFFICE_PURPOSE_AUTHORITY.equals(authority.getAuthority()));
                if (backoffice) {
                    long version = jwtTokenProvider.getBackofficeVersion(token);
                    backofficePasswordService.validateVersion(authentication.getName(), version);
                    request.setAttribute(BACKOFFICE_VERSION_ATTRIBUTE, version);
                } else if (authentication.getAuthorities().stream().anyMatch(authority -> JwtTokenProvider.WEB_PURPOSE_AUTHORITY.equals(authority.getAuthority()))) {
                    webTokenMembershipService.validate(authentication.getName(), (String) authentication.getDetails());
                }
                if (admin && (!backoffice || !systemAdministratorService.isSystemAdministrator(authentication.getName()))) {
                    throw new BadCredentialsException("최고관리자 권한이 유효하지 않습니다.");
                }
                SecurityContextHolder.getContext().setAuthentication(authentication);
                logger.debug("JWT 인증 성공: principal={}", authentication.getName());
            } catch (AuthenticationException e) {
                logger.warn("JWT 인증 실패: {}", e.getMessage());
                SecurityContextHolder.clearContext();
                if (isOptionalJwt(request)) { // 공개 조회는 무효 토큰이어도 익명으로 계속 처리한다
                    filterChain.doFilter(request, response);
                    return;
                }
                if (!response.isCommitted()) {
                    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.setStatus(HttpStatus.UNAUTHORIZED.value());
                    String body = objectMapper.writeValueAsString(Map.of("message", e.getMessage()));
                    response.getWriter().write(body);
                }
                return; // 필터체인 중단
            }
        }
        filterChain.doFilter(request, response);
    }

    private String resolveToken(HttpServletRequest request) {
        String authorizationHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            return authorizationHeader.substring(7);
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            String cookieName = request.getRequestURI().substring(request.getContextPath().length()).startsWith("/api/backoffice/") ? BACKOFFICE_ACCESS_COOKIE_NAME : ACCESS_TOKEN_COOKIE_NAME;
            if (cookieName.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private boolean isOptionalJwt(HttpServletRequest request) {
        try {
            HandlerExecutionChain handlerExecutionChain = requestMappingHandlerMapping.getHandler(request);
            return handlerExecutionChain != null
                    && handlerExecutionChain.getHandler() instanceof HandlerMethod handlerMethod
                    && handlerMethod.getMethod().isAnnotationPresent(ResolveOptionalJwt.class);
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        if (request.getServletPath().startsWith("/actuator/")) {
            return false;
        }
        try {
            HandlerExecutionChain handlerExecutionChain = requestMappingHandlerMapping.getHandler(request);
            if (handlerExecutionChain == null) {
                return true;
            }
            Object handler = handlerExecutionChain.getHandler();
            if (handler instanceof HandlerMethod handlerMethod) {
                Method method = handlerMethod.getMethod();
                boolean hasPreAuthorize = method.isAnnotationPresent(PreAuthorize.class);
                boolean hasSecured = method.isAnnotationPresent(Secured.class);
                if (seesawApiProperties.isContentAccessPolicyEnabled() && method.isAnnotationPresent(ResolveOptionalJwt.class)) return false;
                return !(hasPreAuthorize || hasSecured);
            }
        } catch (Exception e) {
            return true;
        }
        return true;
    }

}
