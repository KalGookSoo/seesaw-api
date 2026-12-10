package kr.me.seesaw.api.staticpage.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Schema(description = "정적 페이지 제목·주소·SEO 수정 요청")
@Builder
public record UpdateStaticPageRequest(
        @Schema(description = "사이트 내 고유 주소 이름(영문 소문자·숫자·하이픈)", example = "about")
        @NotBlank @Size(max = 100) @Pattern(regexp = StaticPageConstraints.SLUG)
        String slug,

        @Schema(description = "제목", example = "모임 소개")
        @NotBlank @Size(max = 255)
        String title,

        @Schema(description = "검색엔진 설명")
        @Size(max = 300)
        String metaDescription,

        @Schema(description = "공유 이미지 URL(https 또는 /api/attachments/...)")
        @Size(max = 500) @Pattern(regexp = "^(https://\\S+|/api/attachments/[0-9a-fA-F-]{36})$")
        String ogImageUrl
) {
}
