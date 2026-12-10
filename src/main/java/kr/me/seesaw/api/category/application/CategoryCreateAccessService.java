package kr.me.seesaw.api.category.application;

import kr.me.seesaw.api.security.SiteAuthorizationService;
import kr.me.seesaw.core.domain.category.CategoryAuthorityName;
import kr.me.seesaw.core.domain.category.CategoryAuthorityRepository;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.role.RoleName;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 카테고리 새 글·일정 작성 가능 여부를 판단한다.
 * 사이트 운영진(MANAGER·STAFF·시스템 관리자)은 항상 작성할 수 있고,
 * 사이트 회원(USER)은 카테고리에 USER 작성 권한이 있을 때만 작성할 수 있다. 비로그인은 작성할 수 없다.
 */
@Service("categoryCreateAccessService")
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CategoryCreateAccessService {
    private final CategoryRepository categories;
    private final CategoryAuthorityRepository authorities;
    private final SiteAuthorizationService sites;

    public boolean canCreate(String categoryId) {
        if (categoryId == null) return false;
        return categories.findById(categoryId)
                .map(category -> sites.isOperatorOfSite(category.getSiteId())
                        || (sites.isMemberOfSite(category.getSiteId()) && hasUserCreate(categoryId)))
                .orElse(false);
    }

    private boolean hasUserCreate(String categoryId) {
        return authorities.findByCategoryId(categoryId).stream()
                .anyMatch(row -> row.getRole() == RoleName.ROLE_USER && row.getAuthority() == CategoryAuthorityName.ARTICLE_CREATE);
    }
}
