package kr.me.seesaw.api.article.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

@Schema(description = "정적 컨텐츠 게시글 순서 변경 커맨드")
public record ReorderStaticContentRequest(
        @Schema(description = "페이지에 표시할 순서대로 나열한 게시글 식별자. 카테고리의 모든 게시글을 담아야 한다")
        @NotNull @NotEmpty
        List<String> articleIds
) {
}
