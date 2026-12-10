package kr.me.seesaw.api.staticpage.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.me.seesaw.core.domain.staticpage.StaticPage;
import lombok.Builder;

import java.time.LocalDateTime;

@Schema(name = "PublishedStaticPageResponse", description = "게시된 정적 페이지")
@Builder
public record PublishedStaticPageResponse(
        @Schema(description = "식별자") String id,
        @Schema(description = "주소 이름") String slug,
        @Schema(description = "제목") String title,
        @Schema(description = "게시 HTML(서버 정제)") String html,
        @Schema(description = "검색엔진 설명") String metaDescription,
        @Schema(description = "공유 이미지 URL") String ogImageUrl,
        @Schema(description = "게시일시") LocalDateTime publishedAt
) {
    public static PublishedStaticPageResponse from(StaticPage page) {
        return PublishedStaticPageResponse.builder()
                .id(page.getId())
                .slug(page.getSlug())
                .title(page.getTitle())
                .html(page.getPublishedHtml())
                .metaDescription(page.getMetaDescription())
                .ogImageUrl(page.getOgImageUrl())
                .publishedAt(page.getPublishedAt())
                .build();
    }
}
