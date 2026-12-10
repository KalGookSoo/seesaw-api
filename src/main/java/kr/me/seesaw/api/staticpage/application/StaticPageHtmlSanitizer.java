package kr.me.seesaw.api.staticpage.application;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 정적 페이지 게시 HTML을 허용 목록으로 정제한다.
 *
 * <ul>
 *     <li>블록 편집기가 만드는 태그만 남긴다. script·iframe·style 태그와 이벤트 속성, 인라인 style은 모두 제거한다.</li>
 *     <li>class는 {@code ss-} 접두 값만 남긴다.</li>
 *     <li>{@code data-*}는 블록 규격에 정한 속성만 남기고, 값 형식이 맞지 않으면 제거한다.</li>
 *     <li>링크는 http·https·mailto·tel과 사이트 상대 경로만, 이미지는 http·https와 사이트 상대 경로만 허용한다.</li>
 * </ul>
 * 규격은 docs/static-page.md를 따른다. 웹앱의 sanitize-html 허용 목록도 이 규칙과 맞춘다.
 */
@Component
public class StaticPageHtmlSanitizer {

    private static final String BASE_URI = "https://static-page.invalid/";

    private static final String[] TAGS = {
            "section", "div", "figure", "figcaption", "h2", "h3", "h4", "p", "br", "strong", "b", "em", "i", "u", "s",
            "a", "span", "ul", "ol", "li", "img", "hr", "table", "thead", "tbody", "tr", "th", "td", "colgroup", "col"
    };

    private static final List<String> DATA_ATTRIBUTES = List.of(
            "data-block", "data-layout", "data-viewer", "data-video-id", "data-provider", "data-autoplay",
            "data-lat", "data-lng", "data-name", "data-address"
    );

    private static final Set<String> BLOCK_TYPES = Set.of("video", "slide", "map");

    private static final Pattern CLASS_NAME = Pattern.compile("^ss-[a-z0-9-]+$");
    private static final Pattern YOUTUBE_ID = Pattern.compile("^[A-Za-z0-9_-]{11}$");
    private static final Pattern COORDINATE = Pattern.compile("^-?\\d{1,3}(\\.\\d{1,10})?$");
    private static final Pattern LAYOUT = Pattern.compile("^[a-z0-9-]{1,20}$");
    private static final Pattern BOOLEAN = Pattern.compile("^(true|false)$");
    private static final Pattern RELATIVE_PATH = Pattern.compile("^/(?!/)[^\\s]*$");
    private static final Pattern SPAN = Pattern.compile("^[1-9]\\d?$");

    private final Safelist safelist = createSafelist();

    private static Safelist createSafelist() {
        Safelist safelist = new Safelist()
                .addTags(TAGS)
                .addAttributes(":all", "class")
                .addAttributes(":all", DATA_ATTRIBUTES.toArray(String[]::new))
                .addAttributes("a", "href", "title")
                .addAttributes("img", "src", "alt", "width", "height", "loading")
                .addAttributes("ol", "start")
                .addAttributes("th", "colspan", "rowspan")
                .addAttributes("td", "colspan", "rowspan")
                .addProtocols("a", "href", "http", "https", "mailto", "tel")
                .addProtocols("img", "src", "http", "https")
                .preserveRelativeLinks(true);
        return safelist;
    }

    public String sanitize(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        String cleaned = Jsoup.clean(html, BASE_URI, safelist, new Document.OutputSettings().prettyPrint(false));
        Document document = Jsoup.parseBodyFragment(cleaned, BASE_URI);
        document.outputSettings().prettyPrint(false);
        for (Element element : document.body().getAllElements()) {
            if (element == document.body()) {
                continue;
            }
            filterClassNames(element);
            filterDataAttributes(element);
            filterUrls(element);
            filterSpans(element);
        }
        // 형식이 맞지 않아 스크립트 블록 표식(data-block)이 빠진 요소는 표식만 없어진 일반 요소로 남는다.
        return document.body().html();
    }

    private void filterClassNames(Element element) {
        if (!element.hasAttr("class")) {
            return;
        }
        String classNames = Arrays.stream(element.attr("class").trim().split("\\s+"))
                .filter(name -> CLASS_NAME.matcher(name).matches())
                .distinct()
                .collect(Collectors.joining(" "));
        if (classNames.isEmpty()) {
            element.removeAttr("class");
        } else {
            element.attr("class", classNames);
        }
    }

    private void filterDataAttributes(Element element) {
        String block = element.attr("data-block");
        if (element.hasAttr("data-block") && !BLOCK_TYPES.contains(block)) {
            element.removeAttr("data-block");
        }
        removeUnless(element, "data-layout", LAYOUT);
        removeUnless(element, "data-viewer", BOOLEAN);
        removeUnless(element, "data-autoplay", BOOLEAN);
        removeUnless(element, "data-video-id", YOUTUBE_ID);
        removeUnless(element, "data-lat", COORDINATE);
        removeUnless(element, "data-lng", COORDINATE);
        if (element.hasAttr("data-provider") && !"youtube".equals(element.attr("data-provider"))) {
            element.removeAttr("data-provider");
        }
        trimLength(element, "data-name", 100);
        trimLength(element, "data-address", 300);
        if ("video".equals(element.attr("data-block")) && !element.hasAttr("data-video-id")) {
            element.removeAttr("data-block");
        }
        if ("map".equals(element.attr("data-block")) && !(element.hasAttr("data-lat") && element.hasAttr("data-lng"))) {
            element.removeAttr("data-block");
        }
    }

    private void filterUrls(Element element) {
        if (element.nameIs("a") && element.hasAttr("href")) {
            String href = element.attr("href").trim();
            if (href.startsWith("/") && !RELATIVE_PATH.matcher(href).matches()) {
                element.removeAttr("href");
            }
            if (element.hasAttr("href") && (href.startsWith("http://") || href.startsWith("https://"))) {
                element.attr("rel", "noopener noreferrer");
            }
        }
        if (element.nameIs("img") && element.hasAttr("src")) {
            String src = element.attr("src").trim();
            if (src.startsWith("/") && !RELATIVE_PATH.matcher(src).matches()) {
                element.remove();
            }
        } else if (element.nameIs("img")) {
            element.remove();
        }
    }

    private void filterSpans(Element element) {
        removeUnless(element, "colspan", SPAN);
        removeUnless(element, "rowspan", SPAN);
    }

    private static void removeUnless(Element element, String attribute, Pattern pattern) {
        if (element.hasAttr(attribute) && !pattern.matcher(element.attr(attribute)).matches()) {
            element.removeAttr(attribute);
        }
    }

    private static void trimLength(Element element, String attribute, int max) {
        if (element.hasAttr(attribute) && element.attr(attribute).length() > max) {
            element.attr(attribute, element.attr(attribute).substring(0, max));
        }
    }

}
