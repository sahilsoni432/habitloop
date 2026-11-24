package com.habitloop.user.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class UserRepositoryTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void cleanDatabase() {
        userRepository.deleteAll();
        tenantRepository.deleteAll();
    }

    @Test
    void tenantScopedLookupCannotReadOrModifyAnotherTenantsUser() {
        TenantEntity tenantA = tenantRepository.save(new TenantEntity("Tenant A", "tenant-a"));
        TenantEntity tenantB = tenantRepository.save(new TenantEntity("Tenant B", "tenant-b"));
        UserEntity userA = userRepository.save(
                new UserEntity(tenantA, "person@example.com", "hash", "Person A", "UTC"));
        UserEntity userB = userRepository.save(
                new UserEntity(tenantB, "person@example.com", "hash", "Person B", "UTC"));

        assertThat(userRepository.findByIdAndTenantId(userA.getId(), tenantB.getId())).isEmpty();
        assertThat(userRepository.findByIdAndTenantId(userB.getId(), tenantA.getId())).isEmpty();
        assertThat(userRepository.findByTenantIdAndEmail(tenantA.getId(), "person@example.com"))
                .get()
                .extracting(UserEntity::getId)
                .isEqualTo(userA.getId());

        userRepository.findByIdAndTenantId(userA.getId(), tenantB.getId())
                .ifPresent(user -> user.updateProfile("Unauthorized", "UTC"));
        assertThat(userRepository.findByIdAndTenantId(userA.getId(), tenantA.getId()))
                .get()
                .extracting(UserEntity::getDisplayName)
                .isEqualTo("Person A");
    }
}
