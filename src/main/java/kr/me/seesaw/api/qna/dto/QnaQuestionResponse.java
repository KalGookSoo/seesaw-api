package kr.me.seesaw.api.qna.dto;

import java.time.LocalDateTime;

/** 문의 목록 항목. */
public record QnaQuestionResponse(
        String id,
        String title,
        String createdBy,
        LocalDateTime createdDate,
        boolean answered,
        int replyCount,
        LocalDateTime lastAnsweredDate
) {}
