package kr.me.seesaw.api.media.application;

import kr.me.seesaw.api.media.InvalidMediaException;
import kr.me.seesaw.api.media.MediaService;
import kr.me.seesaw.api.media.dto.MediaResponse;
import kr.me.seesaw.core.domain.attachment.Attachment;
import kr.me.seesaw.core.domain.attachment.AttachmentRepository;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.support.file.FileManager;
import kr.me.seesaw.framework.context.properties.SeesawApiProperties;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * 편집기 이미지를 사이트 참조 첨부파일(INLINE_IMAGE)로 저장한다.
 * 사이트를 참조하는 첨부파일은 공개 조회 대상이라 게시 페이지에서 바로 쓸 수 있다.
 * 페이지에서 빠진 이미지 정리는 범위 밖이다(KalGookSoo/seesaw#219).
 */
@Service
@RequiredArgsConstructor
public class DefaultMediaService implements MediaService {

    public static final int MAX_FILES = 20;
    public static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    /** SVG는 스크립트를 담을 수 있어 받지 않는다. */
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");

    private final Logger logger = LoggerFactory.getLogger(getClass());

    private final SeesawApiProperties seesawApiProperties;
    private final SiteRepository siteRepository;
    private final AttachmentRepository attachmentRepository;
    private final FileManager fileManager;

    @Transactional
    @Override
    public List<MediaResponse> uploadImages(String siteId, List<MultipartFile> files) {
        siteRepository.findById(siteId).orElseThrow(() -> new NoSuchElementException("사이트를 찾을 수 없습니다. siteId: " + siteId));
        if (files == null || files.isEmpty()) {
            throw new InvalidMediaException("업로드할 이미지를 선택해 주세요.");
        }
        if (files.size() > MAX_FILES) {
            throw new InvalidMediaException("이미지는 한 번에 " + MAX_FILES + "장까지 올릴 수 있습니다.");
        }
        files.forEach(this::validate);
        List<MediaResponse> responses = new ArrayList<>();
        for (MultipartFile file : files) {
            Attachment attachment = new Attachment();
            attachment.setReferenceId(siteId);
            attachment.setPathName(Attachment.Type.INLINE_IMAGE.getPath());
            attachment.setMimeType(file.getContentType());
            attachment.setSize(file.getSize());
            attachment.setOriginalName(file.getOriginalFilename());
            attachment.setName(attachment.generateName(safeName(file.getOriginalFilename())));
            String path = seesawApiProperties.getFilepath() + attachment.getPathName() + File.separator + attachment.getName();
            try {
                fileManager.write(path, file.getBytes());
            } catch (IOException e) {
                throw new IllegalStateException("이미지를 저장하지 못했습니다.", e);
            }
            attachmentRepository.save(attachment);
            responses.add(MediaResponse.from(attachment));
        }
        logger.info("사이트 이미지 업로드: siteId={}, count={}", siteId, responses.size());
        return responses;
    }

    private void validate(MultipartFile file) {
        if (file.isEmpty()) {
            throw new InvalidMediaException("빈 파일은 올릴 수 없습니다.");
        }
        if (file.getContentType() == null || !IMAGE_TYPES.contains(file.getContentType())) {
            throw new InvalidMediaException("JPG, PNG, GIF, WEBP 이미지만 올릴 수 있습니다.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new InvalidMediaException("이미지는 한 장당 10MB까지 올릴 수 있습니다.");
        }
    }

    /** 경로 구분자를 빼서 저장 경로를 벗어나지 않게 한다. */
    private static String safeName(String originalName) {
        String name = originalName == null || originalName.isBlank() ? "image" : originalName;
        return name.replaceAll("[\\\\/]", "_");
    }

}
