package kr.me.seesaw.api.site.application;

import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministratorRepository;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.core.domain.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ManageableSitesTest {
    @Mock UserRepository users;
    @Mock SiteRepository sites;
    @Mock SystemAdministratorRepository administrators;
    @InjectMocks DefaultSiteService service;

    @Test
    void 일반회원_매핑을_제외하고_관리자와_스태프_사이트만_조회한다() {
        User user = mock(User.class);
        when(users.findByUsername("member")).thenReturn(Optional.of(user));
        when(user.getId()).thenReturn("user");
        List<RoleMapping> mappings = List.of(mapping("ROLE_USER", "a"), mapping("ROLE_MANAGER", "b"), mapping("ROLE_STAFF", "c"));
        when(user.getRoleMappings()).thenReturn(mappings);

        service.getManageableSites("member");

        verify(sites).findAllByIdIn(List.of("b", "c"));
        verify(sites, never()).findAll();
    }

    @Test
    void 최고관리자는_매핑없이_전체_사이트를_조회한다() {
        User user = mock(User.class);
        when(users.findByUsername("admin")).thenReturn(Optional.of(user));
        when(user.getId()).thenReturn("admin-id");
        when(administrators.existsByUserId("admin-id")).thenReturn(true);

        service.getManageableSites("admin");

        verify(sites).findAll();
        verify(sites, never()).findAllByIdIn(anyList());
    }

    private RoleMapping mapping(String name, String siteId) {
        RoleMapping mapping = mock(RoleMapping.class);
        Role role = mock(Role.class);
        Site site = mock(Site.class);
        when(mapping.getRole()).thenReturn(role);
        when(mapping.getSite()).thenReturn(site);
        when(role.getName()).thenReturn(name);
        if (!name.equals("ROLE_USER")) when(site.getId()).thenReturn(siteId);
        return mapping;
    }
}
