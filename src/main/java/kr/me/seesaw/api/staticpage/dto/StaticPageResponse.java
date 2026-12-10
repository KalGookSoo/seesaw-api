package kr.me.seesaw.api.staticpage.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.me.seesaw.core.domain.staticpage.StaticPage;
import kr.me.seesaw.core.domain.staticpage.StaticPageStatus;
import lombok.Builder;

import java.time.LocalDateTime;

@Schema(name = "StaticPageResponse", description = "정적 페이지 편집 정보")
@Builder
public record StaticPageResponse(
        @Schema(description = "식별자") String id,
        @Schema(description = "사이트 식별자") String siteId,
        @Schema(description = "주소 이름") String slug,
        @Schema(description = "제목") String title,
        @Schema(description = "게시 상태") StaticPageStatus status,
        @Schema(description = "임시저장 문서(tiptap JSON)") String draftJson,
        @Schema(description = "게시 문서(tiptap JSON)") String publishedJson,
        @Schema(description = "게시 HTML(정제됨)") String publishedHtml,
        @Schema(description = "최근 게시일시") LocalDateTime publishedAt,
        @Schema(description = "최근 게시자") String publishedBy,
        @Schema(description = "검색엔진 설명") String metaDescription,
        @Schema(description = "공유 이미지 URL") String ogImageUrl,
        @Schema(description = "최근 수정일시") LocalDateTime lastModifiedDate,
        @Schema(description = "버전") int version
) {
    public static StaticPageResponse from(StaticPage page) {
        return StaticPageResponse.builder()
                .id(page.getId())
                .siteId(page.getSiteId())
                .slug(page.getSlug())
                .title(page.getTitle())
                .status(page.getStatus())
                .draftJson(page.getDraftJson())
                .publishedJson(page.getPublishedJson())
                .publishedHtml(page.getPublishedHtml())
                .publishedAt(page.getPublishedAt())
                .publishedBy(page.getPublishedBy())
                .metaDescription(page.getMetaDescription())
                .ogImageUrl(page.getOgImageUrl())
                .lastModifiedDate(page.getLastModifiedDate())
                .version(page.getVersion())
                .build();
    }
}
