package kr.me.seesaw.api.category.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import kr.me.seesaw.api.category.CategoryService;
import kr.me.seesaw.api.category.dto.CategoryResponse;
import kr.me.seesaw.api.category.dto.UpdateBackofficeCategoryRequest;
import kr.me.seesaw.api.category.dto.CreateBackofficeCategoryRequest;
import kr.me.seesaw.api.category.dto.CategoryAccessSettings;
import kr.me.seesaw.api.category.application.CategoryAccessSettingsService;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/backoffice/sites/{siteId}/categories")
public class BackofficeCategoryApiController {

    private final CategoryService categoryService;
    private final CategoryAccessSettingsService accessSettingsService;

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.hasManagerRoleForSite(#siteId)")
    @GetMapping
    public ResponseEntity<Map<String, List<CategoryResponse>>> getCategories(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId) {
        return ResponseEntity.ok(Map.of("categories", categoryService.getAllCategoriesBySiteId(siteId)));
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.hasManagerRoleForSite(#siteId)")
    @Operation(summary = "백오피스 카테고리 생성")
    @PostMapping
    public ResponseEntity<Map<String, CategoryResponse>> createCategory(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @Valid @RequestBody CreateBackofficeCategoryRequest request) {
        return ResponseEntity.ok(Map.of("category", categoryService.createBackofficeCategory(siteId, request)));
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.hasManagerRoleForCategory(#categoryId)")
    @Operation(summary = "백오피스 카테고리 기본 정보 수정", description = "카테고리의 소속 사이트와 부모는 변경하지 않습니다.")
    @PutMapping("/{categoryId}")
    public ResponseEntity<Map<String, CategoryResponse>> updateCategory(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId,
            @Valid @RequestBody UpdateBackofficeCategoryRequest request) {
        return ResponseEntity.ok(Map.of("category", categoryService.updateBackofficeCategory(siteId, categoryId, request)));
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.hasManagerRoleForCategory(#categoryId)")
    @Operation(summary = "백오피스 카테고리 삭제", description = "게시글이나 하위 카테고리가 남아 있으면 409로 거절합니다.")
    @DeleteMapping("/{categoryId}")
    public ResponseEntity<Void> deleteCategory(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId) {
        categoryService.deleteBackofficeCategory(siteId, categoryId);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.hasManagerRoleForCategory(#categoryId)")
    @Operation(summary = "백오피스 카테고리 접근 설정 조회", description = "새 권한 모델을 준비하기 위한 설정이며 기존 콘텐츠 인가에는 아직 적용되지 않습니다.")
    @GetMapping("/{categoryId}/access-settings")
    public CategoryAccessSettings getAccessSettings(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId) {
        return accessSettingsService.get(siteId, categoryId);
    }

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.hasManagerRoleForCategory(#categoryId)")
    @Operation(summary = "백오피스 카테고리 접근 설정 저장", description = "새 권한 모델을 준비하기 위한 설정이며 기존 콘텐츠 인가에는 아직 적용되지 않습니다.")
    @PutMapping("/{categoryId}/access-settings")
    public CategoryAccessSettings updateAccessSettings(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String categoryId,
            @Valid @RequestBody CategoryAccessSettings request) {
        return accessSettingsService.update(siteId, categoryId, request);
    }
}
