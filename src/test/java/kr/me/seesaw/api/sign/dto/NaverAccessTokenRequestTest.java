package kr.me.seesaw.api.sign.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NaverAccessTokenRequestTest {

    @Test
    void 로그에는_토큰을_숨기고_JSON_요청에는_유지한다() throws Exception {
        NaverAccessTokenRequest request = new NaverAccessTokenRequest("sensitive-token", "site-id");

        assertThat(request.toString()).doesNotContain("sensitive-token").contains("[REDACTED]", "site-id");
        assertThat(new ObjectMapper().writeValueAsString(request)).contains("sensitive-token");
    }
}
