package kr.me.seesaw.api.staticpage.presentation;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.me.seesaw.api.staticpage.StaticPageService;
import kr.me.seesaw.api.staticpage.dto.PublishedStaticPageResponse;
import kr.me.seesaw.api.staticpage.dto.StaticPageConstraints;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 웹앱이 게시된 정적 페이지를 조회하는 공개 API.
 * 게시된 정적 페이지는 누구나 열람할 수 있다(KalGookSoo/seesaw#220 결정). 게시 취소·미게시 페이지는 404다.
 */
@Tag(name = "정적 페이지")
@Validated
@RestController
@RequiredArgsConstructor
public class StaticPageApiController {

    private final StaticPageService staticPageService;

    @Operation(summary = "주소 이름으로 게시된 정적 페이지 조회")
    @GetMapping("/api/sites/{siteId}/static-pages/{slug}")
    public ResponseEntity<PublishedStaticPageResponse> findPublished(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = StaticPageConstraints.SLUG) String slug) {
        return ResponseEntity.ok(staticPageService.findPublished(siteId, slug));
    }

    @Operation(summary = "카테고리에 연결한 게시된 정적 페이지 조회")
    @GetMapping("/api/categories/{categoryId}/static-page")
    public ResponseEntity<PublishedStaticPageResponse> findPublishedByCategory(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId) {
        return ResponseEntity.ok(staticPageService.findPublishedByCategory(categoryId));
    }

}
