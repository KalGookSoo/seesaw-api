package kr.me.seesaw.api.article.application;

import kr.me.seesaw.api.security.SiteAuthorizationService;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.article.ArticleReadPolicy;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryAuthority;
import kr.me.seesaw.core.domain.category.CategoryAuthorityName;
import kr.me.seesaw.core.domain.category.CategoryAuthorityRepository;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.role.RoleName;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArticleReadAccessService {
    private final CategoryRepository categories;
    private final CategoryAuthorityRepository authorities;
    private final SiteAuthorizationService sites;
    private final PrincipalProvider principalProvider;

    public ArticleReadPolicy.Scope scope(String categoryId) {
        Category category = categories.findById(categoryId).orElseThrow(NoSuchElementException::new);
        String siteId = category.getSite().getId();
        return scope(category, sites.isOperatorOfSite(siteId), sites.isMemberOfSite(siteId));
    }

    /** 사이트의 모든 카테고리 식별자를 읽기 범위별로 나눈다. NONE 범위도 키로 포함한다. */
    public Map<ArticleReadPolicy.Scope, List<String>> scopesOfSite(String siteId) {
        boolean operator = sites.isOperatorOfSite(siteId);
        boolean member = sites.isMemberOfSite(siteId);
        Map<ArticleReadPolicy.Scope, List<String>> result = new EnumMap<>(ArticleReadPolicy.Scope.class);
        for (ArticleReadPolicy.Scope scope : ArticleReadPolicy.Scope.values()) result.put(scope, new ArrayList<>());
        for (Category category : categories.findAllBySiteId(siteId, Sort.unsorted())) {
            result.get(scope(category, operator, member)).add(category.getId());
        }
        return result;
    }

    private ArticleReadPolicy.Scope scope(Category category, boolean operator, boolean member) {
        List<CategoryAuthority> rows = authorities.findByCategoryId(category.getId());
        boolean memberRead = hasRead(rows, RoleName.ROLE_USER);
        boolean anonymousRead = hasRead(rows, RoleName.ROLE_ANONYMOUS);
        return ArticleReadPolicy.scope(operator, member, category.isExposed(), memberRead, anonymousRead);
    }

    public boolean canRead(Article article) {
        String username = currentUsername();
        boolean owner = username != null && Objects.equals(article.getCreatedBy(), username);
        if (!article.isExposed()) {
            String siteId = article.getCategory().getSite().getId();
            return sites.isOperatorOfSite(siteId) || (owner && sites.isMemberOfSite(siteId));
        }
        return ArticleReadPolicy.canRead(scope(article.getCategory().getId()), owner);
    }

    /** 인증된 사용자명을 반환하고 비로그인이면 null을 반환한다. */
    public String currentUsername() {
        Authentication authentication = principalProvider.getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return authentication.getName();
    }

    private boolean hasRead(List<CategoryAuthority> rows, RoleName role) {
        return rows.stream().anyMatch(row -> row.getRole() == role && row.getAuthority() == CategoryAuthorityName.ARTICLE_READ);
    }
}
