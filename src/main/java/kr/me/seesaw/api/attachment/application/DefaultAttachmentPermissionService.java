package kr.me.seesaw.api.attachment.application;

import kr.me.seesaw.api.attachment.AttachmentPermissionService;
import kr.me.seesaw.core.support.authentication.PrincipalProvider;
import kr.me.seesaw.core.domain.attachment.Attachment;
import kr.me.seesaw.core.domain.attachment.AttachmentRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
@RequiredArgsConstructor
@Service
public class DefaultAttachmentPermissionService implements AttachmentPermissionService {

    private final Logger logger = LoggerFactory.getLogger(getClass());

    private final PrincipalProvider principalProvider;

    private final AttachmentRepository attachmentRepository;

    @Override
    public boolean isOwner(String attachmentId) {
        logger.info("첨부파일 소유자 확인: attachmentId={}", attachmentId);
        Authentication authentication = principalProvider.getAuthentication();
        if (authentication == null) {
            return false;
        }
        String username = authentication.getName();
        Attachment attachment = attachmentRepository.getReferenceById(attachmentId);
        return attachment.getCreatedBy().equals(username);
    }

}
