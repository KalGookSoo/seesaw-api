package kr.me.seesaw.api.security.application;

import kr.me.seesaw.core.domain.systemadministrator.SystemAdministratorRepository;
import kr.me.seesaw.core.domain.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SystemAdministratorService {

    private final SystemAdministratorRepository systemAdministratorRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public boolean isSystemAdministrator(String username) {
        if (username == null || username.isBlank()) {
            return false;
        }
        return userRepository.findByUsername(username)
                .map(user -> systemAdministratorRepository.existsByUserId(user.getId()))
                .orElse(false);
    }
}
