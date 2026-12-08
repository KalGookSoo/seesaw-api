package kr.me.seesaw.api.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import java.util.List;

@Builder
@Schema(description = "사이트 회원")
public record SiteMemberResponse(String userId, String email, String name, List<String> roles) {}
