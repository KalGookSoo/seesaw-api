package kr.me.seesaw.api.media.application;

import kr.me.seesaw.api.media.InvalidMediaException;
import kr.me.seesaw.api.media.dto.MediaResponse;
import kr.me.seesaw.core.domain.attachment.Attachment;
import kr.me.seesaw.core.domain.attachment.AttachmentRepository;
import kr.me.seesaw.core.domain.site.Site;
import kr.me.seesaw.core.domain.site.SiteRepository;
import kr.me.seesaw.core.support.file.FileManager;
import kr.me.seesaw.framework.context.properties.SeesawApiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DefaultMediaServiceTest {

    private static final String SITE_ID = "8f14e45f-ea9d-4b1c-a3a4-12c4b2a9c001";

    private final SeesawApiProperties properties = mock(SeesawApiProperties.class);
    private final SiteRepository siteRepository = mock(SiteRepository.class);
    private final AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
    private final FileManager fileManager = mock(FileManager.class);
    private DefaultMediaService service;

    @BeforeEach
    void setup() {
        service = new DefaultMediaService(properties, siteRepository, attachmentRepository, fileManager);
        when(properties.getFilepath()).thenReturn("/tmp/seesaw-test");
        when(siteRepository.findById(SITE_ID)).thenReturn(Optional.of(new Site()));
        when(attachmentRepository.save(any())).thenAnswer(invocation -> {
            Attachment attachment = invocation.getArgument(0);
            attachment.setId("8f14e45f-ea9d-4b1c-a3a4-12c4b2a9c099");
            return attachment;
        });
    }

    private static MultipartFile image(String name, String type) {
        return new MockMultipartFile("files", name, type, new byte[]{1, 2, 3});
    }

    @Test
    @DisplayName("이미지를 사이트 참조 첨부파일로 저장하고 상대 공개 URL을 돌려준다")
    void upload() throws Exception {
        List<MediaResponse> media = service.uploadImages(SITE_ID, List.of(image("a.png", "image/png")));

        assertEquals(1, media.size());
        assertEquals("/api/attachments/8f14e45f-ea9d-4b1c-a3a4-12c4b2a9c099", media.get(0).url());
        verify(fileManager).write(anyString(), any());
    }

    @Test
    @DisplayName("이미지가 아닌 파일, SVG, 21장 이상은 거부한다")
    void reject() {
        assertThrows(InvalidMediaException.class, () -> service.uploadImages(SITE_ID, List.of(image("a.svg", "image/svg+xml"))));
        assertThrows(InvalidMediaException.class, () -> service.uploadImages(SITE_ID, List.of(image("a.html", "text/html"))));
        List<MultipartFile> many = new ArrayList<>();
        for (int i = 0; i < 21; i++) many.add(image("a.png", "image/png"));
        assertThrows(InvalidMediaException.class, () -> service.uploadImages(SITE_ID, many));
        verifyNoInteractions(fileManager);
    }

}
