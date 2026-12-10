package kr.me.seesaw.api.staticpage.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Schema(description = "정적 페이지 임시저장 요청")
@Builder
public record SaveStaticPageDraftRequest(
        @Schema(description = "편집 중인 문서(tiptap JSON)")
        @NotBlank @Size(max = StaticPageConstraints.MAX_DOCUMENT_LENGTH)
        String draftJson
) {
}
