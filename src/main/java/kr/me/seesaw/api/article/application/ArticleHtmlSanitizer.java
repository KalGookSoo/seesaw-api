package kr.me.seesaw.api.article.application;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

import java.util.Map;
import java.util.regex.Pattern;

/** 게시글 본문의 HTML과 인라인 스타일을 제한한다. */
public final class ArticleHtmlSanitizer {

    private static final String LENGTH = "(?:0|[0-9]{1,3}(?:\\.[0-9]+)?(?:px|pt)|[0-9](?:\\.[0-9]+)?(?:em|rem)|(?:100|[0-9]{1,2})(?:\\.[0-9]+)?%)";
    private static final String COLOR = "(?:#[0-9a-fA-F]{3,8}|[a-zA-Z]{1,20}|rgba?\\([0-9.,%\\s]+\\))";
    private static final String BOX = LENGTH + "(?:\\s+" + LENGTH + "){0,3}";
    private static final Map<String, Pattern> STYLES = Map.ofEntries(
            Map.entry("color", Pattern.compile(COLOR)),
            Map.entry("background-color", Pattern.compile(COLOR)),
            Map.entry("font-size", Pattern.compile(LENGTH)),
            Map.entry("line-height", Pattern.compile("(?:[0-9](?:\\.[0-9]+)?|" + LENGTH + ")")),
            Map.entry("font-weight", Pattern.compile("(?:normal|bold|[1-9]00)")),
            Map.entry("font-style", Pattern.compile("(?:normal|italic)")),
            Map.entry("text-align", Pattern.compile("(?:left|right|center|justify)")),
            Map.entry("text-decoration", Pattern.compile("(?:none|underline|line-through)")),
            Map.entry("margin", Pattern.compile("(?:auto|" + BOX + ")")),
            Map.entry("margin-top", Pattern.compile(LENGTH)),
            Map.entry("margin-bottom", Pattern.compile(LENGTH)),
            Map.entry("padding", Pattern.compile(BOX)),
            Map.entry("padding-bottom", Pattern.compile(LENGTH)),
            Map.entry("border-radius", Pattern.compile(BOX)),
            Map.entry("border", Pattern.compile(LENGTH + "\\s+(?:solid|dashed|dotted)\\s+" + COLOR)),
            Map.entry("border-left", Pattern.compile(LENGTH + "\\s+(?:solid|dashed|dotted)\\s+" + COLOR)),
            Map.entry("border-bottom", Pattern.compile(LENGTH + "\\s+(?:solid|dashed|dotted)\\s+" + COLOR)),
            Map.entry("max-width", Pattern.compile(LENGTH)),
            Map.entry("width", Pattern.compile(LENGTH))
    );

    /** 정적 컨텐츠 블록 설정(data-*)과 편집기 체크 목록 속성. */
    private static final String[] DATA_ATTRIBUTES = {
            "data-block", "data-layout", "data-columns", "data-viewer", "data-style", "data-size", "data-variant",
            "data-effect", "data-interval", "data-autoplay", "data-youtube", "data-address", "data-zoom",
            "data-action", "data-category-id", "data-type", "data-checked"
    };
    private static final Pattern BLOCK_CLASS = Pattern.compile("ss-[a-z0-9-]{1,40}");
    private static final Pattern YOUTUBE_ID = Pattern.compile("[A-Za-z0-9_-]{11}");

    private ArticleHtmlSanitizer() {
    }

    public static String clean(String html) {
        Safelist safelist = Safelist.relaxed().preserveRelativeLinks(true)
                .addTags("video", "hr", "s", "figure", "figcaption")
                .addAttributes("video", "src", "controls", "aria-label")
                .addAttributes(":all", "style", "class")
                .addAttributes(":all", DATA_ATTRIBUTES)
                .addProtocols("a", "href", "tel", "sms");
        Document document = Jsoup.parseBodyFragment(Jsoup.clean(html, "http://localhost", safelist));
        for (Element element : document.select("[style]")) {
            StringBuilder safeStyle = new StringBuilder();
            for (String declaration : element.attr("style").split(";")) {
                String[] parts = declaration.split(":", 2);
                if (parts.length != 2) continue;
                String property = parts[0].trim().toLowerCase(java.util.Locale.ROOT);
                String value = parts[1].trim();
                Pattern allowed = STYLES.get(property);
                if (allowed != null && allowed.matcher(value).matches()) {
                    if (!safeStyle.isEmpty()) safeStyle.append("; ");
                    safeStyle.append(property).append(": ").append(value);
                }
            }
            if (safeStyle.isEmpty()) element.removeAttr("style");
            else element.attr("style", safeStyle.toString());
        }
        cleanBlockAttributes(document);
        return document.body().html();
    }

    /** class는 블록용 ss-* 이름만, data-*는 짧은 값만 남긴다. */
    private static void cleanBlockAttributes(Document document) {
        for (Element element : document.select("[class]")) {
            String classes = java.util.Arrays.stream(element.attr("class").trim().split("\\s+"))
                    .filter(name -> BLOCK_CLASS.matcher(name).matches())
                    .distinct()
                    .collect(java.util.stream.Collectors.joining(" "));
            if (classes.isEmpty()) element.removeAttr("class");
            else element.attr("class", classes);
        }
        for (String name : DATA_ATTRIBUTES) {
            for (Element element : document.select("[" + name + "]")) {
                String value = element.attr(name);
                boolean invalid = value.length() > 200 || ("data-youtube".equals(name) && !YOUTUBE_ID.matcher(value).matches());
                if (invalid) element.removeAttr(name);
            }
        }
    }
}
