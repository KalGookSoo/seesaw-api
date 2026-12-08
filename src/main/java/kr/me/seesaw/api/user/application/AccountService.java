package kr.me.seesaw.api.user.application;

import kr.me.seesaw.api.user.dto.AccountListResponse;
import kr.me.seesaw.api.user.dto.AccountDetailResponse;
import kr.me.seesaw.core.domain.user.UserRepository;
import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.api.user.dto.AccountSiteResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.NoSuchElementException;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AccountService {
    private final UserRepository users;
    private final RoleMappingRepository mappings;

    @Transactional(readOnly = true)
    public List<AccountSiteResponse> findSites(String userId) {
        users.findById(userId).orElseThrow(() -> new NoSuchElementException("계정을 찾을 수 없습니다."));
        var sites = new LinkedHashMap<String, AccountSiteResponse>();
        for (var mapping : mappings.findAllByUserId(userId)) {
            if (mapping.getSite() == null || mapping.getRole() == null || !Set.of("ROLE_USER", "ROLE_MANAGER", "ROLE_STAFF").contains(mapping.getRole().getName())) continue;
            var site = mapping.getSite();
            var result = sites.computeIfAbsent(site.getId(), id -> new AccountSiteResponse(id, site.getName(), site.getDomainName(), new ArrayList<>()));
            if (!result.roles().contains(mapping.getRole().getName())) result.roles().add(mapping.getRole().getName());
        }
        return sites.values().stream().sorted(java.util.Comparator.comparing(AccountSiteResponse::name).thenComparing(AccountSiteResponse::id)).toList();
    }

    @Transactional(readOnly = true)
    public Page<AccountListResponse> findAll(String field, String keyword, LocalDateTime from, LocalDateTime until, Pageable pageable) {
        return users.findAccounts(field, keyword, from, until, pageable).map(AccountListResponse::from);
    }

    @Transactional(readOnly = true)
    public AccountDetailResponse find(String id) {
        return users.findById(id).map(AccountDetailResponse::from)
                .orElseThrow(() -> new NoSuchElementException("계정을 찾을 수 없습니다."));
    }
}
