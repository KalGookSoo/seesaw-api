package kr.me.seesaw.api.category.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kr.me.seesaw.core.domain.category.CategoryType;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import lombok.Builder;

@Builder
@Schema(description = "백오피스 카테고리 생성 요청")
public record CreateBackofficeCategoryRequest(
        @NotBlank @Size(max = 255) String name,
        @Size(max = 255) String description,
        @NotNull CategoryType type,
        @NotNull Boolean siteExposed,
        @NotNull @Min(0) Integer siteExposedOrder,
        @NotNull Boolean exposed,
        @NotNull @Min(0) Integer sequence,
        @Schema(description = "연결 정적 페이지 식별자. STATIC_CONTENT 카테고리만 저장한다")
        @Pattern(regexp = PatternMatcher.UUID_V4) String staticPageId,
        @Pattern(regexp = PatternMatcher.UUID_V4) String parentId
) {}
