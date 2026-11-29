package com.cazka.auth.authentication.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.cazka.auth.support.TestRsaKeySupport;
import com.cazka.auth.user.domain.UserRole;
import com.cazka.auth.user.infrastructure.persistence.SpringDataUserRepository;
import com.cazka.auth.user.infrastructure.persistence.UserJpaEntity;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class AuthPostgresTestcontainersTest {

    @Container
    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:18-alpine")
                    .withDatabaseName("cazka")
                    .withUsername("cazka_test")
                    .withPassword("cazka_test");

    @Autowired private SpringDataUserRepository userRepository;

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("cazka.security.jwt.private-key", TestRsaKeySupport::sharedPrivateKeyPem);
        registry.add("cazka.security.jwt.public-key", TestRsaKeySupport::sharedPublicKeyPem);
    }

    @Test
    void manualSqlMigrationAndHibernateValidateShouldWorkOnPostgres18() {
        Instant now = Instant.now();
        UUID id = UUID.randomUUID();
        userRepository.save(
                new UserJpaEntity(
                        id, "pg18_owner", "$argon2id$dummy", UserRole.OWNER, true, now, now));

        assertThat(userRepository.findByUsername("pg18_owner")).isPresent();
    }
}
