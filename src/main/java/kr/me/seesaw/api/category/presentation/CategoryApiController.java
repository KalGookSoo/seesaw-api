package kr.me.seesaw.api.category.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.me.seesaw.api.category.dto.CategoryResponse;
import kr.me.seesaw.api.category.dto.CategoryCapabilitiesResponse;
import kr.me.seesaw.api.category.application.CategoryCreateAccessService;
import kr.me.seesaw.api.category.CategoryService;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/categories")
public class CategoryApiController {
    public final CategoryService categoryService;
    private final CategoryCreateAccessService categoryCreateAccessService;

    @GetMapping("/by-site-id/{siteId}")
    public ResponseEntity<Map<String, List<CategoryResponse>>> getCategories(@PathVariable("siteId") @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId) {
        List<CategoryResponse> models = categoryService.getCategoriesBySiteId(siteId);
        return ResponseEntity.ok(Map.of("categories", models));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, CategoryResponse>> getCategoryById(@PathVariable("id") @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String id) {
        CategoryResponse model = categoryService.getCategoryById(id);
        return ResponseEntity.ok(Map.of("category", model));
    }

    /** 현재 사용자의 카테고리 이용 가능 여부를 조회한다. 비로그인은 작성 불가로 응답한다. */
    @PreAuthorize("permitAll()")
    @GetMapping("/{id}/capabilities")
    public ResponseEntity<CategoryCapabilitiesResponse> getCapabilities(@PathVariable("id") @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String id) {
        return ResponseEntity.ok(CategoryCapabilitiesResponse.builder()
                .canCreate(categoryCreateAccessService.canCreate(id))
                .build());
    }
}
