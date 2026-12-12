package kr.me.seesaw.api.helpdesk.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.me.seesaw.core.domain.attachment.Attachment;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicket;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicketType;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.List;

@Schema(name = "HelpdeskTicketDetailResponse", description = "문의·신고 상세")
@Builder
public record HelpdeskTicketDetailResponse(
        @Schema(description = "식별자")
        String id,

        @Schema(description = "유형")
        HelpdeskTicketType type,

        @Schema(description = "제목 또는 신고 사유")
        String title,

        @Schema(description = "본문 HTML. 이미지·동영상 주소는 /api/attachments/{id} 형식")
        String content,

        @Schema(description = "작성자 이름")
        String authorName,

        @Schema(description = "접수 시점 회신 이메일")
        String replyEmail,

        @Schema(description = "접수일시")
        LocalDateTime createdDate,

        @Schema(description = "첨부파일(본문 이미지·동영상 제외)")
        List<File> files
) {

    @Schema(name = "HelpdeskTicketFile", description = "문의·신고 첨부파일")
    public record File(String id, String name, long size) {
    }

    public static HelpdeskTicketDetailResponse from(HelpdeskTicket ticket, List<Attachment> attachments) {
        return HelpdeskTicketDetailResponse.builder()
                .id(ticket.getId())
                .type(ticket.getType())
                .title(ticket.getTitle())
                .content(ticket.getContent())
                .authorName(ticket.getAuthorName())
                .replyEmail(ticket.getReplyEmail())
                .createdDate(ticket.getCreatedDate())
                .files(attachments.stream()
                        .filter(Attachment::isAttachment)
                        .map(attachment -> new File(attachment.getId(), attachment.getOriginalName(), attachment.getSize()))
                        .toList())
                .build();
    }

}
