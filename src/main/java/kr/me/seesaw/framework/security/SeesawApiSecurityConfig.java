package kr.me.seesaw.framework.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import kr.me.seesaw.framework.context.properties.SeesawApiProperties;
import kr.me.seesaw.framework.web.filter.JwtAuthenticationFilter;
import kr.me.seesaw.framework.web.filter.BackofficeOriginFilter;
import kr.me.seesaw.api.sign.application.BackofficePasswordService;
import kr.me.seesaw.api.sign.application.WebTokenMembershipService;
import kr.me.seesaw.api.security.application.SystemAdministratorService;
import kr.me.seesaw.api.role.RoleService;
import kr.me.seesaw.core.support.audit.IpAddressExtractor;
import kr.me.seesaw.core.support.audit.ServletIpAddressExtractor;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import kr.me.seesaw.core.support.authentication.SecurityPrincipalProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.config.annotation.web.configurers.CorsConfigurer;
import org.springframework.security.config.annotation.web.configurers.SessionManagementConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(securedEnabled = true, jsr250Enabled = true)
@RequiredArgsConstructor
public class SeesawApiSecurityConfig {

    private final SeesawApiProperties seesawApiProperties;

    @Bean
    public PermissionEvaluator seesawPermissionEvaluator(RoleService roleService) {
        return new SeesawPermissionEvaluator(roleService);
    }

    @Bean
    public JwtTokenProvider jwtTokenProvider(@Value("${jwt.secret.key}") String secretKey) {
        return new JwtTokenProvider(secretKey);
    }

    @Bean
    public PrincipalProvider principalProvider() {
        return new SecurityPrincipalProvider();
    }

    @Bean
    public IpAddressExtractor ipAddressExtractor() {
        return new ServletIpAddressExtractor();
    }

    @Bean
    public ObjectMapper objectMapper() {
        return Jackson2ObjectMapperBuilder
                .json()
                .modules(new JavaTimeModule())
                .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider, RequestMappingHandlerMapping requestMappingHandlerMapping, ObjectMapper objectMapper, SystemAdministratorService systemAdministratorService, BackofficePasswordService backofficePasswordService, WebTokenMembershipService webTokenMembershipService) {
        return new JwtAuthenticationFilter(jwtTokenProvider, requestMappingHandlerMapping, objectMapper, systemAdministratorService, backofficePasswordService, webTokenMembershipService, seesawApiProperties);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationFilter jwtAuthenticationFilter) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable);
        http.cors(this::handleCorsPolicies);
        http.authorizeHttpRequests(this::handleAuthorizeHttpRequests);
        http.sessionManagement(this::handleSeesionManagement);

        // JWT 인증 필터 추가
        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        http.addFilterBefore(new BackofficeOriginFilter(seesawApiProperties), JwtAuthenticationFilter.class);

        return http.build();
    }

    private void handleCorsPolicies(CorsConfigurer<HttpSecurity> config) {
        config.configurationSource(request -> {
            CorsConfiguration configuration = new CorsConfiguration();
            configuration.setAllowedOriginPatterns(seesawApiProperties.getCorsAllowedOrigins());
            configuration.setAllowedMethods(Arrays.asList(
                    HttpMethod.GET.name(),
                    HttpMethod.POST.name(),
                    HttpMethod.PUT.name(),
                    HttpMethod.DELETE.name(),
                    HttpMethod.PATCH.name(),
                    HttpMethod.OPTIONS.name()
            ));
            configuration.setAllowedHeaders(List.of("*"));
            configuration.setExposedHeaders(Arrays.asList(
                    HttpHeaders.AUTHORIZATION,
                    HttpHeaders.CONTENT_TYPE,
                    "X-Password-Change-Recommended", "X-Password-Expired"
            ));

            // 인증 정보 허용
            configuration.setAllowCredentials(true);
            // Preflight 요청 캐시 시간 (초)
            configuration.setMaxAge(3600L);
            return configuration;
        });
    }

    private void handleAuthorizeHttpRequests(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry config) {
        config.requestMatchers(new AntPathRequestMatcher("/favicon.png")).permitAll()
                .requestMatchers(new AntPathRequestMatcher("/actuator/info")).permitAll()
                .requestMatchers(new AntPathRequestMatcher("/actuator/health")).permitAll()
                .requestMatchers(new AntPathRequestMatcher("/actuator/**")).access(org.springframework.security.authorization.AuthorizationManagers.allOf(
                        org.springframework.security.authorization.AuthorityAuthorizationManager.hasRole("ADMIN"),
                        org.springframework.security.authorization.AuthorityAuthorizationManager.hasAuthority(JwtTokenProvider.BACKOFFICE_PURPOSE_AUTHORITY)))
                .anyRequest()
                .permitAll();
    }

    private void handleSeesionManagement(SessionManagementConfigurer<HttpSecurity> httpSecuritySessionManagementConfigurer) {
        httpSecuritySessionManagementConfigurer.sessionCreationPolicy(SessionCreationPolicy.STATELESS);
    }

}
