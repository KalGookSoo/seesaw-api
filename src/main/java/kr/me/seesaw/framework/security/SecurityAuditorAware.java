package kr.me.seesaw.framework.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;

import java.util.Optional;

@Configuration
@EnableJpaAuditing
public class SecurityAuditorAware implements AuditorAware<String> {

    /** 인증 정보가 없을 때 기록하는 감사값. Spring Security 익명 사용자 이름과 같다. */
    public static final String ANONYMOUS_AUDITOR = "anonymousUser";

    /** 감사 필드가 null로 남지 않도록, 인증 정보가 없는 비동기·스케줄 맥락에서도 익명 사용자로 기록한다. */
    @Override
    @NonNull
    public Optional<String> getCurrentAuditor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String name = authentication == null ? null : authentication.getName();
        return Optional.of(StringUtils.hasText(name) ? name : ANONYMOUS_AUDITOR);
    }

}
