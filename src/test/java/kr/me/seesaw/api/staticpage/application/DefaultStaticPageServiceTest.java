package kr.me.seesaw.api.staticpage.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.me.seesaw.api.staticpage.InvalidStaticPageContentException;
import kr.me.seesaw.api.staticpage.StaticPageSlugDuplicatedException;
import kr.me.seesaw.api.staticpage.dto.*;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.domain.staticpage.StaticPage;
import kr.me.seesaw.core.domain.staticpage.StaticPageRepository;
import kr.me.seesaw.core.domain.staticpage.StaticPageStatus;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DefaultStaticPageServiceTest {

    private static final String SITE_ID = "8f14e45f-ea9d-4b1c-a3a4-12c4b2a9c001";
    private static final String OTHER_SITE_ID = "8f14e45f-ea9d-4b1c-a3a4-12c4b2a9c002";
    private static final String PAGE_ID = "8f14e45f-ea9d-4b1c-a3a4-12c4b2a9c010";
    private static final String DOC = "{\"type\":\"doc\",\"content\":[]}";

    private final StaticPageRepository staticPageRepository = mock(StaticPageRepository.class);
    private final SiteRepository siteRepository = mock(SiteRepository.class);
    private final CategoryRepository categoryRepository = mock(CategoryRepository.class);
    private final PrincipalProvider principalProvider = mock(PrincipalProvider.class);
    private DefaultStaticPageService service;
    private Site site;

    @BeforeEach
    void setup() {
        service = new DefaultStaticPageService(staticPageRepository, siteRepository, categoryRepository,
                new StaticPageHtmlSanitizer(), principalProvider, new ObjectMapper());
        site = new Site();
        site.setId(SITE_ID);
        when(siteRepository.findById(SITE_ID)).thenReturn(Optional.of(site));
        when(staticPageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private StaticPage page(String slug) {
        StaticPage page = StaticPage.create(site, slug, "소개", DOC);
        page.setId(PAGE_ID);
        when(staticPageRepository.findById(PAGE_ID)).thenReturn(Optional.of(page));
        return page;
    }

    @Test
    @DisplayName("템플릿 없이 만들면 빈 문서로 DRAFT 페이지를 만든다")
    void createWithEmptyDocument() {
        StaticPageResponse response = service.create(SITE_ID, CreateStaticPageRequest.builder().slug("about").title(" 소개 ").build());

        assertEquals("about", response.slug());
        assertEquals("소개", response.title());
        assertEquals(StaticPageStatus.DRAFT, response.status());
        assertEquals(DefaultStaticPageService.EMPTY_DOCUMENT, response.draftJson());
    }

    @Test
    @DisplayName("같은 사이트에 이미 있는 slug면 충돌 예외")
    void createDuplicatedSlug() {
        when(staticPageRepository.existsBySiteIdAndSlug(SITE_ID, "about")).thenReturn(true);

        assertThrows(StaticPageSlugDuplicatedException.class,
                () -> service.create(SITE_ID, CreateStaticPageRequest.builder().slug("about").title("소개").build()));
    }

    @Test
    @DisplayName("문서 JSON이 doc이 아니면 거부한다")
    void rejectInvalidDocument() {
        page("about");

        assertThrows(InvalidStaticPageContentException.class,
                () -> service.saveDraft(SITE_ID, PAGE_ID, SaveStaticPageDraftRequest.builder().draftJson("[1]").build()));
        assertThrows(InvalidStaticPageContentException.class,
                () -> service.saveDraft(SITE_ID, PAGE_ID, SaveStaticPageDraftRequest.builder().draftJson("{oops").build()));
    }

    @Test
    @DisplayName("임시저장은 게시본에 영향을 주지 않는다")
    void draftDoesNotTouchPublished() {
        StaticPage page = page("about");
        when(principalProvider.getAuthentication()).thenReturn(new UsernamePasswordAuthenticationToken("manager", null, List.of()));
        service.publish(SITE_ID, PAGE_ID, PublishStaticPageRequest.builder().json(DOC).html("<p>게시</p>").build());

        service.saveDraft(SITE_ID, PAGE_ID, SaveStaticPageDraftRequest.builder().draftJson("{\"type\":\"doc\",\"content\":[{\"type\":\"ssDivider\"}]}").build());

        assertEquals(DOC, page.getPublishedJson());
        assertEquals("<p>게시</p>", page.getPublishedHtml());
        assertTrue(page.getDraftJson().contains("ssDivider"));
    }

    @Test
    @DisplayName("게시하면 정제한 HTML과 게시자·게시일시를 기록하고, 게시 취소하면 공개 조회에서 빠진다")
    void publishAndUnpublish() {
        StaticPage page = page("about");
        when(principalProvider.getAuthentication()).thenReturn(new UsernamePasswordAuthenticationToken("manager", null, List.of()));
        when(staticPageRepository.findBySiteIdAndSlug(SITE_ID, "about")).thenReturn(Optional.of(page));

        StaticPageResponse published = service.publish(SITE_ID, PAGE_ID, PublishStaticPageRequest.builder().json(DOC).html("<p onclick=\"x\">안녕<script>x</script></p>").build());

        assertEquals(StaticPageStatus.PUBLISHED, published.status());
        assertEquals("<p>안녕</p>", published.publishedHtml());
        assertEquals("manager", published.publishedBy());
        assertNotNull(published.publishedAt());
        assertEquals("<p>안녕</p>", service.findPublished(SITE_ID, "about").html());

        service.unpublish(SITE_ID, PAGE_ID);
        assertThrows(NoSuchElementException.class, () -> service.findPublished(SITE_ID, "about"));
    }

    @Test
    @DisplayName("다른 사이트의 페이지는 찾을 수 없다")
    void otherSitePage() {
        page("about");

        assertThrows(NoSuchElementException.class, () -> service.find(OTHER_SITE_ID, PAGE_ID));
    }

    @Test
    @DisplayName("카테고리에 연결한 게시 페이지를 조회하고, 페이지를 지우면 카테고리 연결만 해제한다")
    void categoryLink() {
        StaticPage page = page("about");
        page.publish(DOC, "<p>a</p>", "manager", java.time.LocalDateTime.now());
        Category category = new Category();
        category.setId("8f14e45f-ea9d-4b1c-a3a4-12c4b2a9c100");
        category.setSiteId(SITE_ID);
        category.setStaticPageId(PAGE_ID);
        when(categoryRepository.findById(category.getId())).thenReturn(Optional.of(category));
        when(categoryRepository.findAllByStaticPageId(PAGE_ID)).thenReturn(List.of(category));

        assertEquals("<p>a</p>", service.findPublishedByCategory(category.getId()).html());

        service.delete(SITE_ID, PAGE_ID);
        assertNull(category.getStaticPageId());
        verify(staticPageRepository).delete(page);
    }

}
