package kr.me.seesaw.api.rolemapping.application;

import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.core.domain.role.Role;
import kr.me.seesaw.core.domain.role.RoleName;
import kr.me.seesaw.core.domain.role.RoleRepository;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.core.domain.user.UserRepository;
import kr.me.seesaw.core.domain.token.BackofficeTokenStateRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collection;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class StaffDelegationService {
    private static final Logger log = LoggerFactory.getLogger(StaffDelegationService.class);
    private final UserRepository users;
    private final SiteRepository sites;
    private final RoleRepository roles;
    private final RoleMappingRepository mappings;
    private final BackofficeTokenStateRepository tokenStates;

    @Transactional
    public void grant(String siteId, String userId, String actor) {
        Site site = sites.findById(siteId).orElseThrow(() -> new NoSuchElementException("사이트를 찾을 수 없습니다."));
        User user = users.findByIdForUpdate(userId).orElseThrow(() -> new NoSuchElementException("계정을 찾을 수 없습니다."));
        Collection<RoleMapping> existing = mappings.findAllByUserIdAndSiteId(userId, siteId);
        if (existing.stream().noneMatch(mapping -> mapping.getRole() != null && mapping.getRole().has(RoleName.ROLE_USER))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "해당 사이트에 가입한 회원에게만 스태프를 부여할 수 있습니다.");
        }
        if (existing.stream().noneMatch(mapping -> mapping.getRole() != null && mapping.getRole().has(RoleName.ROLE_STAFF))) {
            Role role = roles.findByName(RoleName.ROLE_STAFF.name()).orElseThrow(() -> new IllegalStateException("스태프 역할이 설정되지 않았습니다."));
            RoleMapping mapping = new RoleMapping();
            mapping.setUser(user); mapping.setSite(site); mapping.setRole(role);
            mappings.save(mapping);
        }
        log.info("사이트 스태프 부여: actor={}, siteId={}, userId={}", actor, siteId, userId);
    }

    @Transactional
    public void revoke(String siteId, String userId, String actor) {
        sites.findById(siteId).orElseThrow(() -> new NoSuchElementException("사이트를 찾을 수 없습니다."));
        users.findByIdForUpdate(userId).orElseThrow(() -> new NoSuchElementException("계정을 찾을 수 없습니다."));
        boolean exists = mappings.findAllByUserIdAndSiteId(userId, siteId).stream()
                .anyMatch(mapping -> mapping.getRole() != null && mapping.getRole().has(RoleName.ROLE_STAFF));
        if (exists) {
            mappings.deleteByUserIdAndSiteIdAndRoleName(userId, siteId, RoleName.ROLE_STAFF.name());
            tokenStates.findByUserId(userId).ifPresent(state -> state.invalidate());
        }
        log.info("사이트 스태프 회수: actor={}, siteId={}, userId={}", actor, siteId, userId);
    }
}
