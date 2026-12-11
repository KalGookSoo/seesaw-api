package kr.me.seesaw.api.qna.dto;

import java.time.LocalDateTime;

/** 문의 글의 댓글. operator가 true면 운영진 답변이다. */
public record QnaAnswerResponse(
        String id,
        String content,
        String createdBy,
        LocalDateTime createdDate,
        boolean operator
) {}
