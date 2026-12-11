package kr.me.seesaw.api.qna.dto;

import java.time.LocalDateTime;
import java.util.List;

/** 문의 상세: 질문 본문과 댓글(답변) 목록. */
public record QnaQuestionDetailResponse(
        String id,
        String title,
        String content,
        String createdBy,
        LocalDateTime createdDate,
        boolean answered,
        List<QnaAnswerResponse> replies
) {}
