package kr.me.seesaw.api.category.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.me.seesaw.api.category.CategoryService;
import kr.me.seesaw.api.category.dto.CategoryResponse;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.hasManagerRoleForSite(#siteId)")
    @GetMapping
    public ResponseEntity<Map<String, List<CategoryResponse>>> getCategories(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId) {
        return ResponseEntity.ok(Map.of("categories", categoryService.getAllCategoriesBySiteId(siteId)));
    }
}
