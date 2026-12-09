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
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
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
        boolean operator = sites.isOperatorOfSite(siteId);
        boolean member = sites.isMemberOfSite(siteId);
        List<CategoryAuthority> rows = authorities.findByCategoryId(categoryId);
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
