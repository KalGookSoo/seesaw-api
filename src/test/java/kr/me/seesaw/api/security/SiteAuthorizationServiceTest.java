package kr.me.seesaw.api.security;

import kr.me.seesaw.core.domain.article.ArticleRepository;
import kr.me.seesaw.core.domain.attachment.AttachmentRepository;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.event.EventRepository;
import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.core.domain.reply.ReplyRepository;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministratorRepository;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.core.domain.user.UserRepository;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SiteAuthorizationServiceTest {

    @Test
    void 전역_관리자는_사이트_매핑_없이_관리할_수_있다() {
        PrincipalProvider principal = mock(PrincipalProvider.class);
        UserRepository users = mock(UserRepository.class);
        SiteRepository sites = mock(SiteRepository.class);
        SystemAdministratorRepository administrators = mock(SystemAdministratorRepository.class);
        RoleMappingRepository mappings = mock(RoleMappingRepository.class);
        SiteAuthorizationService service = new SiteAuthorizationService(principal, users, mappings,
                mock(CategoryRepository.class), mock(ArticleRepository.class), sites,
                mock(AttachmentRepository.class), mock(ReplyRepository.class), mock(EventRepository.class), administrators);
        User user = new User();
        user.setId("user");
        when(sites.findById("site")).thenReturn(Optional.of(new Site()));
        when(users.findByUsername("admin")).thenReturn(Optional.of(user));
        when(principal.getAuthentication()).thenReturn(new UsernamePasswordAuthenticationToken(
                "admin", "", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        when(administrators.existsByUserId("user")).thenReturn(true);

        assertThat(service.hasManagerRoleForSite("site")).isTrue();
        verifyNoInteractions(mappings);
        assertThat(service.hasManagerRoleForSite("missing")).isFalse();
    }

    @Test
    void 토큰에_관리자_역할이_없으면_전역_등록만으로_관리할_수_없다() {
        PrincipalProvider principal = mock(PrincipalProvider.class);
        UserRepository users = mock(UserRepository.class);
        SiteRepository sites = mock(SiteRepository.class);
        SystemAdministratorRepository administrators = mock(SystemAdministratorRepository.class);
        RoleMappingRepository mappings = mock(RoleMappingRepository.class);
        SiteAuthorizationService service = new SiteAuthorizationService(principal, users, mappings,
                mock(CategoryRepository.class), mock(ArticleRepository.class), sites,
                mock(AttachmentRepository.class), mock(ReplyRepository.class), mock(EventRepository.class), administrators);
        User user = new User();
        user.setId("user");
        when(sites.findById("site")).thenReturn(Optional.of(new Site()));
        when(users.findByUsername("user")).thenReturn(Optional.of(user));
        when(principal.getAuthentication()).thenReturn(new UsernamePasswordAuthenticationToken("user", "", List.of()));

        assertThat(service.hasManagerRoleForSite("site")).isFalse();
        verifyNoInteractions(administrators);
    }
}
