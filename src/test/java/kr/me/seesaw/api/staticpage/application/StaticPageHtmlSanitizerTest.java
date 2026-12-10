package kr.me.seesaw.api.staticpage.application;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StaticPageHtmlSanitizerTest {

    private final StaticPageHtmlSanitizer sanitizer = new StaticPageHtmlSanitizer();

    @Test
    @DisplayName("스크립트·이벤트 속성·인라인 style·iframe을 제거한다")
    void removesScripts() {
        String html = "<section class=\"ss-block ss-text\" style=\"color:red\" onclick=\"alert(1)\"><p>안녕<script>alert(1)</script></p></section><iframe src=\"https://evil\"></iframe>";

        String result = sanitizer.sanitize(html);

        assertEquals("<section class=\"ss-block ss-text\"><p>안녕</p></section>", result);
    }

    @Test
    @DisplayName("class는 ss- 접두 값만 남긴다")
    void keepsOnlySsClasses() {
        assertEquals("<div class=\"ss-block ss-divider\"><hr></div>", sanitizer.sanitize("<div class=\"ss-block evil ss-divider\"><hr></div>"));
        assertEquals("<p>본문</p>", sanitizer.sanitize("<p class=\"text-red\">본문</p>"));
    }

    @Test
    @DisplayName("javascript 링크와 이미지 주소는 제거하고 상대 경로·https는 남긴다")
    void filtersUrls() {
        String result = sanitizer.sanitize("<a href=\"javascript:alert(1)\">x</a><a href=\"https://example.com\">y</a><img src=\"/api/attachments/8f14e45f-ea9d-4b1c-a3a4-12c4b2a9c001\" alt=\"a\"><img src=\"javascript:alert(1)\">");

        assertEquals("<a>x</a><a href=\"https://example.com\" rel=\"noopener noreferrer\">y</a><img src=\"/api/attachments/8f14e45f-ea9d-4b1c-a3a4-12c4b2a9c001\" alt=\"a\">", result);
    }

    @Test
    @DisplayName("정해진 data-* 속성만 남기고 값 형식이 틀리면 제거한다")
    void filtersDataAttributes() {
        assertEquals("<div class=\"ss-block ss-video\" data-block=\"video\" data-video-id=\"dQw4w9WgXcQ\" data-provider=\"youtube\"></div>",
                sanitizer.sanitize("<div class=\"ss-block ss-video\" data-block=\"video\" data-video-id=\"dQw4w9WgXcQ\" data-provider=\"youtube\" data-foo=\"bar\"></div>"));
        assertEquals("<div class=\"ss-block ss-video\"></div>",
                sanitizer.sanitize("<div class=\"ss-block ss-video\" data-block=\"video\" data-video-id=\"\\\" onload=x\"></div>"));
        assertEquals("<div data-block=\"map\" data-lat=\"36.35\" data-lng=\"127.38\" data-name=\"대전역\"></div>",
                sanitizer.sanitize("<div data-block=\"map\" data-lat=\"36.35\" data-lng=\"127.38\" data-name=\"대전역\"></div>"));
        assertEquals("<div></div>", sanitizer.sanitize("<div data-block=\"evil\"></div>"));
    }

    @Test
    @DisplayName("표 셀 병합 속성은 숫자만 허용한다")
    void filtersTableSpans() {
        assertEquals("<table><tbody><tr><td colspan=\"1\">a</td></tr></tbody></table>",
                sanitizer.sanitize("<table><tbody><tr><td colspan=\"1\" rowspan=\"x\" style=\"width:10px\">a</td></tr></tbody></table>"));
    }

    @Test
    @DisplayName("빈 입력은 빈 문자열을 돌려준다")
    void blank() {
        assertEquals("", sanitizer.sanitize(null));
        assertEquals("", sanitizer.sanitize("  "));
    }

}
