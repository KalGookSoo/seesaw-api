package kr.me.seesaw.api.article.application;

import kr.me.seesaw.api.article.ArticleService;
import kr.me.seesaw.api.article.StaticContentArticleService;
import kr.me.seesaw.api.article.dto.ArticleResponse;
import kr.me.seesaw.api.article.dto.CreateArticleRequest;
import kr.me.seesaw.api.article.dto.UpdateArticleRequest;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.article.ArticleRepository;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.category.CategoryType;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;

@Transactional
@Service
@RequiredArgsConstructor
public class DefaultStaticContentArticleService implements StaticContentArticleService {

    /** 공개 조회(GET /api/articles/static-content)와 같은 순서 */
    static final Sort PAGE_ORDER = Sort.by(Sort.Order.asc("fixedOrder"), Sort.Order.desc("createdDate"));

    private final Logger logger = LoggerFactory.getLogger(getClass());

    private final ArticleService articleService;

    private final ArticleRepository articleRepository;

    private final CategoryRepository categoryRepository;

    @Transactional(readOnly = true)
    @Override
    public List<ArticleResponse> findAll(String siteId, String categoryId) {
        requireStaticContentCategory(siteId, categoryId);
        return findArticles(categoryId).stream().map(ArticleResponse::new).toList();
    }

    @Override
    public ArticleResponse create(String siteId, String categoryId, CreateArticleRequest command) throws IOException {
        requireStaticContentCategory(siteId, categoryId);
        command.setCategoryId(categoryId);
        if (command.getFixedOrder() == null) {
            // 새 게시글은 페이지 맨 끝에 붙인다
            command.setFixedOrder(findArticles(categoryId).size() + 1);
        }
        return articleService.create(command);
    }

    @Override
    public ArticleResponse update(String siteId, String categoryId, String articleId, UpdateArticleRequest command) throws IOException {
        requireStaticContentCategory(siteId, categoryId);
        Article article = requireArticle(categoryId, articleId);
        command.setCategoryId(categoryId);
        command.setFixed(article.isFixed());
        if (command.getFixedOrder() == null) {
            command.setFixedOrder(article.getFixedOrder());
        }
        return articleService.update(articleId, command);
    }

    @Override
    public void delete(String siteId, String categoryId, String articleId) {
        requireStaticContentCategory(siteId, categoryId);
        requireArticle(categoryId, articleId);
        articleService.delete(articleId);
    }

    @Override
    public List<ArticleResponse> reorder(String siteId, String categoryId, List<String> articleIds) {
        requireStaticContentCategory(siteId, categoryId);
        List<Article> articles = findArticles(categoryId);
        Set<String> currentIds = articles.stream().map(Article::getId).collect(Collectors.toSet());
        if (articleIds.size() != currentIds.size() || !currentIds.equals(new HashSet<>(articleIds))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "카테고리의 모든 게시글을 한 번씩 담아야 합니다.");
        }
        logger.info("정적 컨텐츠 게시글 순서 변경: categoryId={}, articleIds={}", categoryId, articleIds);
        for (Article article : articles) {
            article.setFixedOrder(articleIds.indexOf(article.getId()) + 1);
        }
        return findArticles(categoryId).stream().map(ArticleResponse::new).toList();
    }

    private List<Article> findArticles(String categoryId) {
        return articleRepository.findAllByCategoryId(categoryId, Pageable.unpaged(PAGE_ORDER)).getContent();
    }

    private void requireStaticContentCategory(String siteId, String categoryId) {
        categoryRepository.findById(categoryId)
                .filter(category -> siteId.equals(category.getSiteId()))
                .filter(category -> category.getType() == CategoryType.STATIC_CONTENT)
                .map(Category::getId)
                .orElseThrow(() -> new NoSuchElementException("해당 사이트의 정적 컨텐츠 카테고리를 찾을 수 없습니다. categoryId: " + categoryId));
    }

    private Article requireArticle(String categoryId, String articleId) {
        return articleRepository.findById(articleId)
                .filter(article -> categoryId.equals(article.getCategoryId()))
                .orElseThrow(() -> new NoSuchElementException("카테고리의 게시글을 찾을 수 없습니다. articleId: " + articleId));
    }

}
