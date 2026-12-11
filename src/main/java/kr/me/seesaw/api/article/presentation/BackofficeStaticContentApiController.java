package kr.me.seesaw.api.article.presentation;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.me.seesaw.api.article.StaticContentArticleService;
import kr.me.seesaw.api.article.dto.ArticleResponse;
import kr.me.seesaw.api.article.dto.CreateArticleRequest;
import kr.me.seesaw.api.article.dto.ReorderStaticContentRequest;
import kr.me.seesaw.api.article.dto.UpdateArticleRequest;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * 백오피스 정적 컨텐츠 편집. STATIC_CONTENT 카테고리의 게시글을 블록처럼 작성·정렬한다.
 * 사이트의 MANAGER·STAFF와 시스템 관리자가 작성자와 관계없이 편집한다.
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/backoffice/sites/{siteId}/categories/{categoryId}/articles")
public class BackofficeStaticContentApiController {

    private static final String OPERATOR = "hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.isOperatorOfSite(#siteId)";

    private final StaticContentArticleService staticContentArticleService;

    @PreAuthorize(OPERATOR)
    @Operation(summary = "정적 컨텐츠 게시글 목록", description = "페이지 표시 순서(고정순서 오름차순)로 반환합니다.")
    @GetMapping
    public ResponseEntity<Map<String, List<ArticleResponse>>> getArticles(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId) {
        return ResponseEntity.ok(Map.of("articles", staticContentArticleService.findAll(siteId, categoryId)));
    }

    @PreAuthorize(OPERATOR)
    @Operation(summary = "정적 컨텐츠 게시글 작성", description = "multipart. 고정순서를 비우면 페이지 맨 끝에 붙입니다.")
    @PostMapping
    public ResponseEntity<Map<String, ArticleResponse>> create(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId,
            @Valid CreateArticleRequest command) throws IOException {
        return ResponseEntity.ok(Map.of("article", staticContentArticleService.create(siteId, categoryId, command)));
    }

    @PreAuthorize(OPERATOR)
    @Operation(summary = "정적 컨텐츠 게시글 수정", description = "multipart. 고정순서를 비우면 기존 순서를 유지합니다.")
    @PostMapping("/{articleId}")
    public ResponseEntity<Map<String, ArticleResponse>> update(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String articleId,
            @Valid UpdateArticleRequest command) throws IOException {
        return ResponseEntity.ok(Map.of("article", staticContentArticleService.update(siteId, categoryId, articleId, command)));
    }

    @PreAuthorize(OPERATOR)
    @Operation(summary = "정적 컨텐츠 게시글 삭제")
    @DeleteMapping("/{articleId}")
    public ResponseEntity<Void> delete(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String articleId) {
        staticContentArticleService.delete(siteId, categoryId, articleId);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize(OPERATOR)
    @Operation(summary = "정적 컨텐츠 게시글 순서 변경")
    @PutMapping("/order")
    public ResponseEntity<Map<String, List<ArticleResponse>>> reorder(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId,
            @Valid @RequestBody ReorderStaticContentRequest request) {
        return ResponseEntity.ok(Map.of("articles", staticContentArticleService.reorder(siteId, categoryId, request.articleIds())));
    }

}
