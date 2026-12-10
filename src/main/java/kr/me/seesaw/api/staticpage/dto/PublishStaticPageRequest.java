package kr.me.seesaw.api.staticpage.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Schema(description = "정적 페이지 게시 요청")
@Builder
public record PublishStaticPageRequest(
        @Schema(description = "게시할 문서(tiptap JSON)")
        @NotBlank @Size(max = StaticPageConstraints.MAX_DOCUMENT_LENGTH)
        String json,

        @Schema(description = "게시할 HTML. 서버에서 허용 목록으로 정제해 저장한다")
        @NotBlank @Size(max = StaticPageConstraints.MAX_DOCUMENT_LENGTH)
        String html
) {
}
