package kr.me.seesaw.api.qna.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 운영진 답변 작성 요청. */
public record CreateQnaAnswerRequest(@NotBlank @Size(max = 5000) String content) {}
