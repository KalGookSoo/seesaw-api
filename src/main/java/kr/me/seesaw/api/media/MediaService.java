package kr.me.seesaw.api.media;

import kr.me.seesaw.api.media.dto.MediaResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface MediaService {

    List<MediaResponse> uploadImages(String siteId, List<MultipartFile> files);

}
