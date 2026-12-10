package kr.me.seesaw.api.article.application;

import kr.me.seesaw.api.security.SiteAuthorizationService;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.article.ArticleReadPolicy;
import kr.me.seesaw.core.domain.category.*;
import kr.me.seesaw.core.domain.mapping.RoleMappingRepository;
import kr.me.seesaw.core.domain.role.RoleName;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministratorRepository;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ArticleReadAccessServiceTest {
    private final CategoryRepository categories = mock(CategoryRepository.class);
    private final CategoryAuthorityRepository authorities = mock(CategoryAuthorityRepository.class);
    private final SiteAuthorizationService sites = mock(SiteAuthorizationService.class);
    private final PrincipalProvider principal = mock(PrincipalProvider.class);
    private final ArticleReadAccessService service = new ArticleReadAccessService(categories, authorities, sites, principal,
            mock(RoleMappingRepository.class), mock(SystemAdministratorRepository.class));
    private Category category;

    @BeforeEach
    void setup() {
        Site site = new Site(); site.setId("site-a");
        category = new Category(); category.setId("category-a"); category.setSite(site); category.setExposed(true);
        when(categories.findById("category-a")).thenReturn(Optional.of(category));
        when(authorities.findByCategoryId("category-a")).thenReturn(List.of());
        when(principal.getAuthentication()).thenReturn(UsernamePasswordAuthenticationToken.authenticated("author", "", List.of()));
    }

    @Test
    void 회원은_불용_카테고리에서도_본인_글만_읽는다() {
        when(sites.isMemberOfSite("site-a")).thenReturn(true);
        category.setExposed(false);
        Article mine = new Article(); mine.setCategory(category); mine.setCreatedBy("author"); mine.setExposed(true);
        Article other = new Article(); other.setCategory(category); other.setCreatedBy("other"); other.setExposed(true);
        assertEquals(ArticleReadPolicy.Scope.OWN, service.scope("category-a"));
        assertTrue(service.canRead(mine));
        assertFalse(service.canRead(other));
    }

    @Test
    void 탈퇴자는_본인_글이라도_회원_예외를_얻지_않는다() {
        Article mine = new Article(); mine.setCategory(category); mine.setCreatedBy("author");
        assertFalse(service.canRead(mine));
    }

    @Test
    void 같은_사이트_운영자는_불용_카테고리의_타인글도_읽는다() {
        when(sites.isOperatorOfSite("site-a")).thenReturn(true);
        category.setExposed(false);
        Article other = new Article(); other.setCategory(category); other.setCreatedBy("other");
        assertTrue(service.canRead(other));
        verify(sites).isOperatorOfSite("site-a");
    }

    @Test
    void 익명_읽기가_허용되면_해당_사이트_회원도_타인_글을_읽는다() {
        when(sites.isMemberOfSite("site-a")).thenReturn(true);
        when(authorities.findByCategoryId("category-a")).thenReturn(List.of(new CategoryAuthority(category, RoleName.ROLE_ANONYMOUS, CategoryAuthorityName.ARTICLE_READ)));
        assertEquals(ArticleReadPolicy.Scope.ALL, service.scope("category-a"));
    }

    @Test
    void 비노출_게시글은_공개_카테고리여도_타인에게_노출되지_않는다() {
        when(authorities.findByCategoryId("category-a")).thenReturn(List.of(new CategoryAuthority(category, RoleName.ROLE_ANONYMOUS, CategoryAuthorityName.ARTICLE_READ)));
        Article other = new Article(); other.setCategory(category); other.setCreatedBy("other"); other.setExposed(false);
        assertFalse(service.canRead(other));
        when(sites.isOperatorOfSite("site-a")).thenReturn(true);
        assertTrue(service.canRead(other));
    }
}
