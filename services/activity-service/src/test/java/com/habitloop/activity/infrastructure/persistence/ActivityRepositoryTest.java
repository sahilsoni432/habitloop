package com.habitloop.activity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import java.util.UUID;

import com.habitloop.activity.domain.ActivityFrequency;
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
class ActivityRepositoryTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @BeforeEach
    void cleanDatabase() {
        activityLogRepository.deleteAll();
        activityRepository.deleteAll();
    }

    @Test
    void tenantAndOwnerScopedLookupCannotReadOrModifyAnotherUsersActivity() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID userA = UUID.randomUUID();
        UUID userB = UUID.randomUUID();
        ActivityEntity activityA = activityRepository.save(new ActivityEntity(
                tenantA, userA, "Walk A", null, ActivityFrequency.DAILY, "", LocalTime.NOON, "UTC"));
        ActivityEntity activityB = activityRepository.save(new ActivityEntity(
                tenantB, userB, "Walk B", null, ActivityFrequency.DAILY, "", LocalTime.NOON, "UTC"));

        assertThat(activityRepository.findByIdAndTenantIdAndUserIdAndDeletedAtIsNull(
                activityA.getId(), tenantB, userA)).isEmpty();
        assertThat(activityRepository.findByIdAndTenantIdAndUserIdAndDeletedAtIsNull(
                activityB.getId(), tenantA, userB)).isEmpty();
        assertThat(activityRepository.findByIdAndTenantIdAndUserIdAndDeletedAtIsNull(
                activityA.getId(), tenantA, userB)).isEmpty();

        activityRepository.findByIdAndTenantIdAndUserIdAndDeletedAtIsNull(
                        activityA.getId(), tenantB, userA)
                .ifPresent(activity -> activity.update(
                        "Unauthorized", null, ActivityFrequency.DAILY, "", LocalTime.NOON, "UTC"));
        assertThat(activityRepository.findByIdAndTenantIdAndUserIdAndDeletedAtIsNull(
                        activityA.getId(), tenantA, userA))
                .get()
                .extracting(ActivityEntity::getName)
                .isEqualTo("Walk A");
    }
}
