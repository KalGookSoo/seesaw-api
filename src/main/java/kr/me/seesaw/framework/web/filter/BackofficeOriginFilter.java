package kr.me.seesaw.framework.web.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.me.seesaw.framework.context.properties.SeesawApiProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

@RequiredArgsConstructor
public class BackofficeOriginFilter extends OncePerRequestFilter {
    private final SeesawApiProperties properties;

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.startsWith("/api/backoffice/") && !"OPTIONS".equals(request.getMethod())) {
            CorsConfiguration allowed = new CorsConfiguration();
            allowed.setAllowedOrigins(properties.getBackofficeAllowedOrigins());
            String origin = request.getHeader("Origin");
            if (origin == null || allowed.checkOrigin(origin) == null) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
