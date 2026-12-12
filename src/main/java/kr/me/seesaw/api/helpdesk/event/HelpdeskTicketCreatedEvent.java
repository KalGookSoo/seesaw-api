package kr.me.seesaw.api.helpdesk.event;

import java.util.Map;

/** 문의·신고가 저장되었다. 메일은 커밋 후 보낸다. */
public record HelpdeskTicketCreatedEvent(String ticketId, String replyEmail, String subject, String viewName, Map<String, String> values) {
}
