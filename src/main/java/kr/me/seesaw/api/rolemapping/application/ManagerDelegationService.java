package kr.me.seesaw.api.rolemapping.application;

import kr.me.seesaw.core.domain.mapping.RoleMapping;
import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.core.domain.role.RoleName;
import kr.me.seesaw.core.domain.role.RoleRepository;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.domain.token.BackofficeTokenStateRepository;
import kr.me.seesaw.core.domain.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class ManagerDelegationService {
    private static final Logger log = LoggerFactory.getLogger(ManagerDelegationService.class);
    private final SiteRepository sites;
    private final UserRepository users;
    private final RoleRepository roles;
    private final RoleMappingRepository mappings;
    private final BackofficeTokenStateRepository tokenStates;

    @Transactional
    public void grant(String siteId, String userId, String actor) {
        var site = sites.findByIdForUpdate(siteId).orElseThrow(() -> new NoSuchElementException("사이트를 찾을 수 없습니다."));
        var user = users.findByIdForUpdate(userId).orElseThrow(() -> new NoSuchElementException("계정을 찾을 수 없습니다."));
        var existing = mappings.findAllByUserIdAndSiteId(userId, siteId);
        if (existing.stream().noneMatch(mapping -> mapping.getRole() != null && mapping.getRole().has(RoleName.ROLE_USER)))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "해당 사이트에 가입한 회원에게만 관리자를 부여할 수 있습니다.");
        if (existing.stream().noneMatch(mapping -> mapping.getRole() != null && mapping.getRole().has(RoleName.ROLE_MANAGER))) {
            var role = roles.findByName(RoleName.ROLE_MANAGER.name()).orElseThrow(() -> new IllegalStateException("관리자 역할이 설정되지 않았습니다."));
            var mapping = new RoleMapping(); mapping.setUser(user); mapping.setSite(site); mapping.setRole(role); mappings.save(mapping);
        }
        log.info("사이트 관리자 부여: actor={}, siteId={}, userId={}", actor, siteId, userId);
    }

    @Transactional
    public void revoke(String siteId, String userId, String actor) {
        sites.findByIdForUpdate(siteId).orElseThrow(() -> new NoSuchElementException("사이트를 찾을 수 없습니다."));
        users.findByIdForUpdate(userId).orElseThrow(() -> new NoSuchElementException("계정을 찾을 수 없습니다."));
        boolean exists = mappings.findAllByUserIdAndSiteId(userId, siteId).stream().anyMatch(mapping -> mapping.getRole() != null && mapping.getRole().has(RoleName.ROLE_MANAGER));
        if (exists) {
            long count = mappings.findAllBySiteIdAndRoleNameIn(siteId, List.of(RoleName.ROLE_MANAGER.name())).stream().map(mapping -> mapping.getUser().getId()).distinct().count();
            if (count <= 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "마지막 사이트 관리자는 회수할 수 없습니다. 다른 관리자를 먼저 지정해 주세요.");
            mappings.deleteByUserIdAndSiteIdAndRoleName(userId, siteId, RoleName.ROLE_MANAGER.name());
            tokenStates.findByUserId(userId).ifPresent(state -> state.invalidate());
        }
        log.info("사이트 관리자 회수: actor={}, siteId={}, userId={}", actor, siteId, userId);
    }
}
