package kr.me.seesaw.api.category.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kr.me.seesaw.core.domain.category.CategoryType;
import lombok.Builder;

@Builder
@Schema(description = "백오피스 카테고리 기본 정보 수정 요청")
public record UpdateBackofficeCategoryRequest(
        @NotBlank @Size(max = 255) String name,
        @Size(max = 255) String description,
        @NotNull CategoryType type,
        @NotNull Boolean siteExposed,
        @NotNull @Min(0) Integer siteExposedOrder,
        @NotNull Boolean exposed,
        @NotNull @Min(0) Integer sequence
) {}
