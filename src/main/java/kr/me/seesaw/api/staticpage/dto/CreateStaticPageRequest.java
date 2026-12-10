package kr.me.seesaw.api.staticpage.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Schema(description = "정적 페이지 생성 요청")
@Builder
public record CreateStaticPageRequest(
        @Schema(description = "사이트 내 고유 주소 이름(영문 소문자·숫자·하이픈)", example = "about")
        @NotBlank @Size(max = 100) @Pattern(regexp = StaticPageConstraints.SLUG)
        String slug,

        @Schema(description = "제목", example = "모임 소개")
        @NotBlank @Size(max = 255)
        String title,

        @Schema(description = "처음 편집할 문서(tiptap JSON). 템플릿을 고르면 템플릿 문서를 보낸다")
        @Size(max = StaticPageConstraints.MAX_DOCUMENT_LENGTH)
        String draftJson
) {
}
