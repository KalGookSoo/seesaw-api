package kr.me.seesaw.api.media.presentation;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.me.seesaw.api.media.MediaService;
import kr.me.seesaw.api.media.dto.MediaResponse;
import kr.me.seesaw.core.support.pattern.PatternMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@Tag(name = "백오피스 사이트 미디어")
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/backoffice/sites/{siteId}/media")
public class BackofficeMediaApiController {

    private final MediaService mediaService;

    @PreAuthorize("hasAuthority('TOKEN_PURPOSE_BACKOFFICE') and @siteAuthorizationService.isOperatorOfSite(#siteId)")
    @Operation(summary = "편집기 이미지 업로드", description = "JPG·PNG·GIF·WEBP, 한 장당 10MB, 한 번에 20장까지 올립니다.")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, List<MediaResponse>>> upload(
            @PathVariable @NotBlank @Pattern(regexp = PatternMatcher.UUID_V4) String siteId,
            @RequestPart("files") List<MultipartFile> files) {
        return ResponseEntity.ok(Map.of("media", mediaService.uploadImages(siteId, files)));
    }

}
