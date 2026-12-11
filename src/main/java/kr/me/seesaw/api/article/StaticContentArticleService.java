package kr.me.seesaw.api.article;

import kr.me.seesaw.api.article.dto.ArticleResponse;
import kr.me.seesaw.api.article.dto.CreateArticleRequest;
import kr.me.seesaw.api.article.dto.UpdateArticleRequest;

import java.io.IOException;
import java.util.List;

/**
 * 백오피스 정적 컨텐츠 편집. STATIC_CONTENT 카테고리의 게시글들을 순서대로 이어 붙여 한 페이지를 구성한다.
 */
public interface StaticContentArticleService {

    List<ArticleResponse> findAll(String siteId, String categoryId);

    ArticleResponse create(String siteId, String categoryId, CreateArticleRequest command) throws IOException;

    ArticleResponse update(String siteId, String categoryId, String articleId, UpdateArticleRequest command) throws IOException;

    void delete(String siteId, String categoryId, String articleId);

    List<ArticleResponse> reorder(String siteId, String categoryId, List<String> articleIds);

}
