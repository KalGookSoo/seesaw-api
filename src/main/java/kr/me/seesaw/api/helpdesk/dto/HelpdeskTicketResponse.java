package kr.me.seesaw.api.helpdesk.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicket;
import kr.me.seesaw.core.domain.helpdesk.HelpdeskTicketType;
import lombok.Builder;

import java.time.LocalDateTime;

@Schema(name = "HelpdeskTicketResponse", description = "문의·신고 목록 항목")
@Builder
public record HelpdeskTicketResponse(
        @Schema(description = "식별자")
        String id,

        @Schema(description = "유형")
        HelpdeskTicketType type,

        @Schema(description = "제목 또는 신고 사유")
        String title,

        @Schema(description = "작성자 이름")
        String authorName,

        @Schema(description = "접수일시")
        LocalDateTime createdDate
) {

    public static HelpdeskTicketResponse from(HelpdeskTicket ticket) {
        return HelpdeskTicketResponse.builder()
                .id(ticket.getId())
                .type(ticket.getType())
                .title(ticket.getTitle())
                .authorName(ticket.getAuthorName())
                .createdDate(ticket.getCreatedDate())
                .build();
    }

}
