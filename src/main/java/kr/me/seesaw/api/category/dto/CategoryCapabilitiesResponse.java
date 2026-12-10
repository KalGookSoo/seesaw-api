package kr.me.seesaw.api.category.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

@Schema(name = "CategoryCapabilitiesResponse", description = "카테고리 이용 가능 여부 응답")
@Builder
public record CategoryCapabilitiesResponse(
        @Schema(description = "새 글·일정 작성 가능 여부")
        boolean canCreate
) {
}
