package kr.me.seesaw.api.staticpage.presentation;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.me.seesaw.api.staticpage.StaticPageService;
import kr.me.seesaw.api.staticpage.dto.*;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 백오피스 정적 페이지 관리 API. 대상 사이트의 MANAGER·STAFF와 시스템 관리자가 사용한다.
 */
@Tag(name = "백오피스 정적 페이지")
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/backoffice/sites/{siteId}/static-pages")
@PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.isOperatorOfSite(#siteId)")
public class BackofficeStaticPageApiController {

    private final StaticPageService staticPageService;

    @Operation(summary = "정적 페이지 목록")
    @GetMapping
    public ResponseEntity<Map<String, List<StaticPageSummaryResponse>>> findAll(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId) {
        return ResponseEntity.ok(Map.of("staticPages", staticPageService.findAll(siteId)));
    }

    @Operation(summary = "정적 페이지 생성")
    @PostMapping
    public ResponseEntity<StaticPageResponse> create(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @Valid @RequestBody CreateStaticPageRequest request) {
        return ResponseEntity.ok(staticPageService.create(siteId, request));
    }

    @Operation(summary = "정적 페이지 상세")
    @GetMapping("/{pageId}")
    public ResponseEntity<StaticPageResponse> find(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String pageId) {
        return ResponseEntity.ok(staticPageService.find(siteId, pageId));
    }

    @Operation(summary = "정적 페이지 제목·주소·SEO 수정")
    @PutMapping("/{pageId}")
    public ResponseEntity<StaticPageResponse> update(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String pageId,
            @Valid @RequestBody UpdateStaticPageRequest request) {
        return ResponseEntity.ok(staticPageService.update(siteId, pageId, request));
    }

    @Operation(summary = "정적 페이지 임시저장", description = "게시본에는 영향을 주지 않습니다.")
    @PutMapping("/{pageId}/draft")
    public ResponseEntity<StaticPageResponse> saveDraft(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String pageId,
            @Valid @RequestBody SaveStaticPageDraftRequest request) {
        return ResponseEntity.ok(staticPageService.saveDraft(siteId, pageId, request));
    }

    @Operation(summary = "정적 페이지 게시", description = "HTML은 서버 허용 목록으로 정제해 저장합니다.")
    @PostMapping("/{pageId}/publish")
    public ResponseEntity<StaticPageResponse> publish(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String pageId,
            @Valid @RequestBody PublishStaticPageRequest request) {
        return ResponseEntity.ok(staticPageService.publish(siteId, pageId, request));
    }

    @Operation(summary = "정적 페이지 게시 취소")
    @PostMapping("/{pageId}/unpublish")
    public ResponseEntity<StaticPageResponse> unpublish(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String pageId) {
        return ResponseEntity.ok(staticPageService.unpublish(siteId, pageId));
    }

    @Operation(summary = "정적 페이지 삭제", description = "연결한 카테고리는 남기고 연결만 해제합니다.")
    @DeleteMapping("/{pageId}")
    public ResponseEntity<Void> delete(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String pageId) {
        staticPageService.delete(siteId, pageId);
        return ResponseEntity.noContent().build();
    }

}
