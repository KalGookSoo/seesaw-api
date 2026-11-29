package kr.me.seesaw.api.notification.application;

import kr.me.seesaw.api.notification.HelpdeskService;
import kr.me.seesaw.api.notification.event.InquiryCreatedEvent;
import kr.me.seesaw.api.notification.MailService;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.core.domain.user.UserRepository;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import kr.me.seesaw.core.support.message.CmsMessageSource;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Transactional
@RequiredArgsConstructor
@Service
public class DefaultHelpdeskService implements HelpdeskService {

    private final SiteRepository siteRepository;
    private final UserRepository userRepository;
    private final PrincipalProvider principalProvider;
    private final MailProperties properties;
    private final CmsMessageSource messageSource;
    private final MailService mailService;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public void sendToHelpdesk(String siteId, String title, String content) {
        User user = getAuthenticatedUser();
        Site site = siteRepository.findById(siteId)
                .orElseThrow(() -> new IllegalArgumentException("사이트를 찾을 수 없습니다. siteId: " + siteId));
        String from = user.getEmail().toString();
        String subject = String.format("[%s][%s] %s", messageSource.getMessage("label.inquiry"), site.getName(), title);
        Map<String, String> values = Map.of(
                "from", from,
                "siteName", site.getName(),
                "title", title,
                "content", content
        );
        mailService.send(from, new String[]{properties.getUsername()}, subject, "mail/send_to_helpdesk", values);
        eventPublisher.publishEvent(new InquiryCreatedEvent(siteId, title, content, user.getUsername(), "inquiry-created:" + java.util.UUID.randomUUID()));
    }

    private User getAuthenticatedUser() {
        Authentication authentication = principalProvider.getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("계정 정보를 찾을 수 없습니다.");
        }
        return userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("계정 정보를 찾을 수 없습니다."));
    }

}
