package kr.me.seesaw.api.article.application;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ArticleHtmlSanitizerTest {

    @Test
    void preservesSafeStylesAndRemovesUnsafeHtmlAndStyles() {
        String result = ArticleHtmlSanitizer.clean("""
                <div style="background-color: #eef8f2; padding: 22px 24px; border-left: 5px solid #50a985; position: fixed; z-index: 999999; margin-top: -100px; background-image: url(https://example.com/x)">
                  <p style="color: #176448; font-weight: 700" onclick="alert(1)">내용</p><script>alert(1)</script>
                </div>
                """);

        assertTrue(result.contains("background-color: #eef8f2"));
        assertTrue(result.contains("padding: 22px 24px"));
        assertTrue(result.contains("border-left: 5px solid #50a985"));
        assertTrue(result.contains("color: #176448"));
        assertFalse(result.contains("position"));
        assertFalse(result.contains("z-index"));
        assertFalse(result.contains("-100px"));
        assertFalse(result.contains("url("));
        assertFalse(result.contains("onclick"));
        assertFalse(result.contains("script"));
    }

    @Test
    void preservesStaticContentBlockClassesAndSettings() {
        String result = ArticleHtmlSanitizer.clean("""
                <div class="ss-block ss-buttons evil-class" data-block="buttons" data-onload="x" onclick="alert(1)">
                  <a class="ss-button" href="tel:010-1234-5678" data-action="tel">전화</a>
                  <a class="ss-button" href="sms:01012345678" data-action="sms">문자</a>
                  <a class="ss-button" href="#top" data-action="top">위로</a>
                  <a class="ss-button" href="/categories/c1" data-action="page" data-category-id="c1">메뉴</a>
                  <a href="javascript:alert(1)">나쁜 링크</a>
                </div>
                <div class="ss-block ss-video" data-block="video" data-youtube="dQw4w9WgXcQ"><img src="https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"></div>
                <div class="ss-block ss-video" data-block="video" data-youtube="&quot;><script>"></div>
                <figure class="ss-gallery-item"><img src="blob:http://localhost/x"><figcaption><strong>제목</strong></figcaption></figure>
                <div class="ss-divider" data-style="dashed"><hr></div><p><s>취소</s></p>
                <ul data-type="taskList"><li data-type="taskItem" data-checked="true"><p>할 일</p></li></ul>
                """);

        assertTrue(result.contains("class=\"ss-block ss-buttons\""));
        assertFalse(result.contains("evil-class"));
        assertFalse(result.contains("data-onload"));
        assertFalse(result.contains("onclick"));
        assertTrue(result.contains("href=\"tel:010-1234-5678\""));
        assertTrue(result.contains("href=\"sms:01012345678\""));
        assertTrue(result.contains("href=\"#top\""));
        assertTrue(result.contains("href=\"/categories/c1\""));
        assertTrue(result.contains("data-category-id=\"c1\""));
        assertFalse(result.contains("javascript"));
        assertTrue(result.contains("data-youtube=\"dQw4w9WgXcQ\""));
        assertFalse(result.contains("<script"));
        assertTrue(result.contains("<figure class=\"ss-gallery-item\">"));
        assertTrue(result.contains("<figcaption>"));
        assertTrue(result.contains("<hr>"));
        assertTrue(result.contains("<s>취소</s>"));
        assertTrue(result.contains("data-type=\"taskItem\" data-checked=\"true\""));
    }
}
