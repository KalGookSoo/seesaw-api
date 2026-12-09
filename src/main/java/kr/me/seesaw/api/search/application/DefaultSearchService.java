package kr.me.seesaw.api.search.application;

import kr.me.seesaw.api.article.application.ArticleReadAccessService;
import kr.me.seesaw.api.search.dto.SearchArticleResponse;
import kr.me.seesaw.api.search.dto.SearchCategoryResponse;
import kr.me.seesaw.api.search.dto.SearchResponse;
import kr.me.seesaw.api.search.dto.SearchResultMeta;
import kr.me.seesaw.core.domain.article.Article;
import kr.me.seesaw.core.domain.article.ArticleQueryRepository;
import kr.me.seesaw.core.domain.article.ArticleReadPolicy;
import kr.me.seesaw.core.domain.article.ArticleRepository;
import kr.me.seesaw.core.domain.category.Category;
import kr.me.seesaw.core.domain.category.CategoryRepository;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.framework.context.properties.SeesawApiProperties;
import lombok.RequiredArgsConstructor;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Entities;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DefaultSearchService implements SearchService {

    private static final int PREVIEW_LENGTH = 160;

    private final CategoryRepository categoryRepository;
    private final ArticleRepository articleRepository;
    private final SiteRepository siteRepository;
    private final ArticleQueryRepository articleQueryRepository;
    private final ArticleReadAccessService articleReadAccessService;
    private final SeesawApiProperties seesawApiProperties;

    @Transactional(readOnly = true)
    @Override
    public SearchResponse search(String siteId, String keyword, int page, int limit) {
        String normalizedKeyword = keyword.trim();
        siteRepository.findById(siteId)
                .orElseThrow(() -> new java.util.NoSuchElementException("사이트를 찾을 수 없습니다. siteId: " + siteId));
        PageRequest pageRequest = PageRequest.of(page, limit + 1);

        List<Category> categoryResults = categoryRepository.search(siteId, normalizedKeyword, pageRequest);
        List<Article> articleResults;
        long articleTotalCount;
        if (seesawApiProperties.isContentAccessPolicyEnabled()) {
            Map<ArticleReadPolicy.Scope, List<String>> scopes = articleReadAccessService.scopesOfSite(siteId);
            List<String> readable = scopes.get(ArticleReadPolicy.Scope.ALL);
            List<String> own = scopes.get(ArticleReadPolicy.Scope.OWN);
            String username = articleReadAccessService.currentUsername();
            articleResults = articleQueryRepository.searchSiteVisible(siteId, normalizedKeyword, readable, own, username,
                    (int) pageRequest.getOffset(), pageRequest.getPageSize());
            articleTotalCount = articleQueryRepository.countSiteVisible(siteId, normalizedKeyword, readable, own, username);
        } else {
            articleResults = articleRepository.search(siteId, normalizedKeyword, pageRequest);
            articleTotalCount = articleRepository.countSearch(siteId, normalizedKeyword);
        }
        long categoryTotalCount = categoryRepository.countSearch(siteId, normalizedKeyword);
        boolean categoryHasMore = categoryResults.size() > limit;
        boolean articleHasMore = articleResults.size() > limit;
        List<SearchCategoryResponse> categories = categoryResults.stream()
                .limit(limit)
                .map(this::toCategoryResponse)
                .toList();
        List<SearchArticleResponse> articles = articleResults.stream()
                .limit(limit)
                .map(this::toArticleResponse)
                .toList();

        return new SearchResponse(normalizedKeyword, categories, articles,
                new SearchResultMeta(page, limit, categoryTotalCount, articleTotalCount, categoryHasMore, articleHasMore));
    }

    private SearchCategoryResponse toCategoryResponse(Category category) {
        String url = category.getType() == null || category.getType().name().equals("NONE")
                ? "/"
                : String.format("/articles?categoryType=%s&categoryId=%s", category.getType(), category.getId());
        return new SearchCategoryResponse(category.getId(), category.getName(), category.getDescription(), category.getType(), url);
    }

    private SearchArticleResponse toArticleResponse(Article article) {
        String content = article.getContent() == null ? "" : article.getContent();
        String plainContent = Jsoup.parse(Entities.unescape(content)).text().replaceAll("\\s+", " ").trim();
        String preview = plainContent.length() > PREVIEW_LENGTH
                ? plainContent.substring(0, PREVIEW_LENGTH) + "…"
                : plainContent;
        String url = String.format("/articles/%s", article.getId());
        return new SearchArticleResponse(article.getId(), article.getTitle(), preview, article.getCategoryId(), article.getCreatedDate(), url);
    }
}
