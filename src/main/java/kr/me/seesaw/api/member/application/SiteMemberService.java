package kr.me.seesaw.api.member.application;

import kr.me.seesaw.api.member.dto.SiteMemberResponse;
import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.core.domain.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SiteMemberService {
    private final UserRepository users;
    private final RoleMappingRepository mappings;
    private static final Set<String> SITE_ROLES = Set.of("ROLE_USER", "ROLE_MANAGER", "ROLE_STAFF");

    @Transactional(readOnly = true)
    public Page<SiteMemberResponse> findAll(String siteId, String keyword, Pageable pageable) {
        var page = users.findSiteMembers(siteId, keyword, pageable);
        var ids = page.getContent().stream().map(user -> user.getId()).toList();
        Map<String, java.util.List<String>> roles = ids.isEmpty() ? Map.of() : mappings.findAllBySiteIdAndUserIdIn(siteId, ids).stream()
                .filter(mapping -> mapping.getRole() != null && SITE_ROLES.contains(mapping.getRole().getName()))
                .collect(Collectors.groupingBy(mapping -> mapping.getUser().getId(), Collectors.mapping(mapping -> mapping.getRole().getName(), Collectors.collectingAndThen(Collectors.toSet(), set -> set.stream().sorted().toList()))));
        return page.map(user -> SiteMemberResponse.builder().userId(user.getId())
                .email(user.getEmail().isEmpty() ? null : user.getEmail().toString()).name(user.getName())
                .roles(roles.getOrDefault(user.getId(), java.util.List.of())).build());
    }
}
