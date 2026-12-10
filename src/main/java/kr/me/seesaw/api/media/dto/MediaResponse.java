package kr.me.seesaw.api.media.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.me.seesaw.core.domain.attachment.Attachment;
import lombok.Builder;

@Schema(name = "MediaResponse", description = "업로드한 미디어")
@Builder
public record MediaResponse(
        @Schema(description = "첨부파일 식별자") String id,
        @Schema(description = "사이트 상대 공개 URL. 웹앱은 /api 프록시로 연다", example = "/api/attachments/8f14e45f-ea9d-4b1c-a3a4-12c4b2a9c001") String url,
        @Schema(description = "원본 파일명") String originalName,
        @Schema(description = "MIME 타입") String mimeType,
        @Schema(description = "크기(byte)") long size
) {
    public static MediaResponse from(Attachment attachment) {
        return MediaResponse.builder()
                .id(attachment.getId())
                .url("/api/attachments/" + attachment.getId())
                .originalName(attachment.getOriginalName())
                .mimeType(attachment.getMimeType())
                .size(attachment.getSize())
                .build();
    }
}
