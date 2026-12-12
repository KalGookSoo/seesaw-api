package kr.me.seesaw.api.helpdesk.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicketType;
import lombok.Builder;
import org.hibernate.validator.constraints.Length;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Schema(description = "사이트 문의·신고 접수 요청")
@Builder
public record CreateHelpdeskTicketRequest(
        @Schema(description = "사이트 식별자", example = "8f14e45f-ea9d-4b1c-a3a4-12c4b2a9c001")
        @NotBlank
        String siteId,

        @Schema(description = "유형(INQUIRY, REPORT)", example = "INQUIRY")
        @NotNull
        HelpdeskTicketType type,

        @Schema(description = "제목 또는 신고 사유", example = "서비스 이용 문의")
        @NotBlank
        @Length(max = 100)
        String title,

        @Schema(description = "본문 HTML", example = "<p>안녕하세요. 문의드립니다.</p>")
        @NotBlank
        @Length(max = 100_000)
        String content,

        @Schema(description = "첨부파일")
        List<MultipartFile> multipartFiles,

        @Schema(description = "본문 이미지. 본문의 blob: 이미지와 같은 순서")
        List<MultipartFile> inlineImages,

        @Schema(description = "본문 동영상. 본문의 blob: 동영상과 같은 순서")
        List<MultipartFile> inlineVideos
) {

    public CreateHelpdeskTicketRequest {
        multipartFiles = HelpdeskUploads.present(multipartFiles);
        inlineImages = HelpdeskUploads.present(inlineImages);
        inlineVideos = HelpdeskUploads.present(inlineVideos);
    }

    @AssertTrue(message = "문의 또는 신고만 접수할 수 있습니다.")
    public boolean isTypeValid() {
        return type != HelpdeskTicketType.BUSINESS;
    }

    @AssertTrue(message = "내용을 입력해 주세요.")
    public boolean isContentValid() {
        return HelpdeskUploads.hasContent(content);
    }

    @AssertTrue(message = "첨부파일은 최대 50MB까지 업로드할 수 있습니다.")
    public boolean isMultipartFilesValid() {
        return HelpdeskUploads.within(multipartFiles, 50 * HelpdeskUploads.MB);
    }

    @AssertTrue(message = "이미지는 jpg, png, gif, webp, heic 형식으로 최대 50MB까지 업로드할 수 있습니다.")
    public boolean isInlineImagesValid() {
        return HelpdeskUploads.images(inlineImages) && HelpdeskUploads.within(inlineImages, 50 * HelpdeskUploads.MB);
    }

    @AssertTrue(message = "동영상은 mp4, webm, mov 형식으로 최대 200MB까지 업로드할 수 있습니다.")
    public boolean isInlineVideosValid() {
        return HelpdeskUploads.videos(inlineVideos) && HelpdeskUploads.within(inlineVideos, 200 * HelpdeskUploads.MB);
    }

}
