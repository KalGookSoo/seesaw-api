package kr.me.seesaw.api.article.application;

import kr.me.seesaw.api.article.ArticleService;
import kr.me.seesaw.api.article.dto.CreateArticleRequest;
import kr.me.seesaw.api.article.dto.UpdateArticleRequest;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.article.ArticleRepository;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.category.CategoryType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DefaultStaticContentArticleServiceTest {

    private static final String SITE = "site";
    private static final String CATEGORY = "category";

    private ArticleService articleService;
    private ArticleRepository articleRepository;
    private CategoryRepository categoryRepository;
    private DefaultStaticContentArticleService service;

    @BeforeEach
    void setUp() {
        articleService = mock(ArticleService.class);
        articleRepository = mock(ArticleRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        service = new DefaultStaticContentArticleService(articleService, articleRepository, categoryRepository);
    }

    @Test
    void 정적_컨텐츠가_아닌_카테고리는_거부한다() {
        givenCategory(SITE, CategoryType.BOARD);
        assertThrows(NoSuchElementException.class, () -> service.findAll(SITE, CATEGORY));
    }

    @Test
    void 다른_사이트의_카테고리는_거부한다() {
        givenCategory("other", CategoryType.STATIC_CONTENT);
        assertThrows(NoSuchElementException.class, () -> service.findAll(SITE, CATEGORY));
    }

    @Test
    void 새_게시글은_페이지_끝에_붙인다() throws Exception {
        givenCategory(SITE, CategoryType.STATIC_CONTENT);
        givenArticles(article("a", 1), article("b", 2));
        CreateArticleRequest request = new CreateArticleRequest();
        request.setCategoryId("ignored");

        service.create(SITE, CATEGORY, request);

        assertEquals(CATEGORY, request.getCategoryId());
        assertEquals(3, request.getFixedOrder());
        verify(articleService).create(request);
    }

    @Test
    void 수정할_때_순서를_비우면_기존_순서를_유지한다() throws Exception {
        givenCategory(SITE, CategoryType.STATIC_CONTENT);
        Article existing = article("a", 4);
        when(articleRepository.findById("a")).thenReturn(Optional.of(existing));
        UpdateArticleRequest request = new UpdateArticleRequest();

        service.update(SITE, CATEGORY, "a", request);

        assertEquals(4, request.getFixedOrder());
        assertEquals(CATEGORY, request.getCategoryId());
        verify(articleService).update(eq("a"), any());
    }

    @Test
    void 다른_카테고리의_게시글은_삭제하지_않는다() {
        givenCategory(SITE, CategoryType.STATIC_CONTENT);
        Article other = article("x", 1);
        other.setCategoryId("another");
        when(articleRepository.findById("x")).thenReturn(Optional.of(other));

        assertThrows(NoSuchElementException.class, () -> service.delete(SITE, CATEGORY, "x"));
        verify(articleService, never()).delete(any());
    }

    @Test
    void 순서를_요청한_목록대로_다시_매긴다() {
        givenCategory(SITE, CategoryType.STATIC_CONTENT);
        Article a = article("a", 1);
        Article b = article("b", 2);
        Article c = article("c", 3);
        givenArticles(a, b, c);

        service.reorder(SITE, CATEGORY, List.of("c", "a", "b"));

        assertEquals(1, c.getFixedOrder());
        assertEquals(2, a.getFixedOrder());
        assertEquals(3, b.getFixedOrder());
    }

    @Test
    void 순서_변경은_카테고리의_모든_게시글을_담아야_한다() {
        givenCategory(SITE, CategoryType.STATIC_CONTENT);
        givenArticles(article("a", 1), article("b", 2));

        assertThrows(ResponseStatusException.class, () -> service.reorder(SITE, CATEGORY, List.of("a")));
        assertThrows(ResponseStatusException.class, () -> service.reorder(SITE, CATEGORY, List.of("a", "a")));
    }

    private void givenCategory(String siteId, CategoryType type) {
        Category category = new Category();
        category.setId(CATEGORY);
        category.setSiteId(siteId);
        category.setType(type);
        when(categoryRepository.findById(CATEGORY)).thenReturn(Optional.of(category));
    }

    private void givenArticles(Article... articles) {
        when(articleRepository.findAllByCategoryId(eq(CATEGORY), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(articles)));
    }

    private static Article article(String id, int order) {
        Article article = new Article();
        article.setId(id);
        article.setCategoryId(CATEGORY);
        article.setFixedOrder(order);
        return article;
    }
}
