package kr.me.seesaw.api.security.application;

import jakarta.persistence.EntityManager;
import kr.me.seesaw.core.domain.systemadministrator.SystemAdministrator;
import kr.me.seesaw.core.domain.user.User;
import kr.me.seesaw.core.domain.user.UserRepository;
import kr.me.seesaw.framework.TestDataInitializerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestDataInitializerConfig.class)
@Transactional
class SystemAdministratorServiceTest {

    @Autowired private SystemAdministratorService service;
    @Autowired private UserRepository users;
    @Autowired private EntityManager entityManager;

    @Test
    void 시스템_관리자_테이블의_등록_여부로_판별한다() {
        User user = users.findByUsername("user").orElseThrow();
        entityManager.persist(new SystemAdministrator(user));
        entityManager.flush();

        assertThat(service.isSystemAdministrator("user")).isTrue();
        assertThat(service.isSystemAdministrator("admin")).isFalse();
        assertThat(service.isSystemAdministrator("unknown")).isFalse();
        assertThat(service.isSystemAdministrator(null)).isFalse();
    }
}
