package kr.me.seesaw.api.helpdesk.dto;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Set;

/** 문의·신고 요청의 첨부파일과 본문 검증을 함께 쓴다. */
final class HelpdeskUploads {

    static final long MB = 1024L * 1024L;

    /** 본문에 넣을 수 있는 이미지. svg처럼 스크립트를 담을 수 있는 형식은 받지 않는다. */
    private static final Set<String> IMAGE_MIME_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp", "image/heic", "image/heif");

    private static final Set<String> VIDEO_MIME_TYPES = Set.of("video/mp4", "video/webm", "video/quicktime");

    private HelpdeskUploads() {
    }

    static List<MultipartFile> present(List<MultipartFile> files) {
        return files == null ? List.of() : files.stream().filter(file -> file != null && !file.isEmpty()).toList();
    }

    static boolean within(List<MultipartFile> files, long maxSize) {
        return files.stream().allMatch(file -> file.getSize() <= maxSize);
    }

    static boolean images(List<MultipartFile> files) {
        return files.stream().allMatch(file -> file.getContentType() != null && IMAGE_MIME_TYPES.contains(file.getContentType()));
    }

    static boolean videos(List<MultipartFile> files) {
        return files.stream().allMatch(file -> file.getContentType() != null && VIDEO_MIME_TYPES.contains(file.getContentType()));
    }

    /** 편집기가 보내는 빈 문단만 있는 본문은 내용이 없는 것으로 본다. */
    static boolean hasContent(String html) {
        if (html == null) return false;
        Document document = Jsoup.parseBodyFragment(html);
        return !document.text().isBlank() || !document.select("img, video, [data-youtube]").isEmpty();
    }

}
