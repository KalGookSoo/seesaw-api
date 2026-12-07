package kr.me.seesaw.api.user.application;

import kr.me.seesaw.api.user.dto.AccountListResponse;
import kr.me.seesaw.core.domain.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AccountService {
    private final UserRepository users;

    @Transactional(readOnly = true)
    public Page<AccountListResponse> findAll(String field, String keyword, LocalDateTime from, LocalDateTime until, Pageable pageable) {
        return users.findAccounts(field, keyword, from, until, pageable).map(AccountListResponse::from);
    }
}
