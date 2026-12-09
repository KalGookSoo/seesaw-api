package kr.me.seesaw.api.activity.dto;

import java.time.LocalDateTime;

public record ActivityResponse(
        String id, String type, String articleId, String title, String preview,
        String categoryId, String categoryName, String articleType, LocalDateTime createdDate,
        // false면 관리자가 불용 처리한 카테고리의 글이다.
        boolean categoryExposed
) {
}
