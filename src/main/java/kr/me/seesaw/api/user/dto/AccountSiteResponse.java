package kr.me.seesaw.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import java.util.List;

@Builder
@Schema(description = "계정에 연결된 사이트와 사이트별 역할")
public record AccountSiteResponse(String id, String name, String domain, List<String> roles) {
}
