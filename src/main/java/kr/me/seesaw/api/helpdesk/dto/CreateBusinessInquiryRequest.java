package kr.me.seesaw.api.helpdesk.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import org.hibernate.validator.constraints.Length;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Schema(description = "비즈니스 문의 접수 요청")
@Builder
public record CreateBusinessInquiryRequest(
        @Schema(description = "이름 또는 회사명", example = "홍길동")
        @NotBlank
        @Length(max = 50)
        String name,

        @Schema(description = "회신 이메일", example = "hong@example.com")
        @NotBlank
        @Email
        @Length(max = 100)
        String email,

        @Schema(description = "제목", example = "홈페이지 제작 문의")
        @NotBlank
        @Length(max = 100)
        String title,

        @Schema(description = "본문 HTML", example = "<p>견적을 받고 싶습니다.</p>")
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

    private static final int MAX_FILES = 5;

    public CreateBusinessInquiryRequest {
        multipartFiles = HelpdeskUploads.present(multipartFiles);
        inlineImages = HelpdeskUploads.present(inlineImages);
        inlineVideos = HelpdeskUploads.present(inlineVideos);
    }

    @AssertTrue(message = "내용을 입력해 주세요.")
    public boolean isContentValid() {
        return HelpdeskUploads.hasContent(content);
    }

    @AssertTrue(message = "이미지, 동영상, 첨부파일은 모두 합해 5개까지 업로드할 수 있습니다.")
    public boolean isFileCountValid() {
        return multipartFiles.size() + inlineImages.size() + inlineVideos.size() <= MAX_FILES;
    }

    @AssertTrue(message = "첨부파일은 최대 50MB까지 업로드할 수 있습니다.")
    public boolean isMultipartFilesValid() {
        return HelpdeskUploads.within(multipartFiles, 50 * HelpdeskUploads.MB);
    }

    @AssertTrue(message = "이미지는 jpg, png, gif, webp, heic 형식으로 최대 10MB까지 업로드할 수 있습니다.")
    public boolean isInlineImagesValid() {
        return HelpdeskUploads.images(inlineImages) && HelpdeskUploads.within(inlineImages, 10 * HelpdeskUploads.MB);
    }

    @AssertTrue(message = "동영상은 mp4, webm, mov 형식으로 최대 50MB까지 업로드할 수 있습니다.")
    public boolean isInlineVideosValid() {
        return HelpdeskUploads.videos(inlineVideos) && HelpdeskUploads.within(inlineVideos, 50 * HelpdeskUploads.MB);
    }

}
