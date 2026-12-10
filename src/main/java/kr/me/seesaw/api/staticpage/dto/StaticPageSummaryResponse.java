package kr.me.seesaw.api.staticpage.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.me.seesaw.core.domain.staticpage.StaticPage;
import kr.me.seesaw.core.domain.staticpage.StaticPageStatus;
import lombok.Builder;

import java.time.LocalDateTime;

@Schema(name = "StaticPageSummaryResponse", description = "정적 페이지 목록 항목")
@Builder
public record StaticPageSummaryResponse(
        @Schema(description = "식별자") String id,
        @Schema(description = "주소 이름") String slug,
        @Schema(description = "제목") String title,
        @Schema(description = "게시 상태") StaticPageStatus status,
        @Schema(description = "최근 게시일시") LocalDateTime publishedAt,
        @Schema(description = "최근 수정일시") LocalDateTime lastModifiedDate
) {
    public static StaticPageSummaryResponse from(StaticPage page) {
        return StaticPageSummaryResponse.builder()
                .id(page.getId())
                .slug(page.getSlug())
                .title(page.getTitle())
                .status(page.getStatus())
                .publishedAt(page.getPublishedAt())
                .lastModifiedDate(page.getLastModifiedDate())
                .build();
    }
}
