package com.habitloop.challenge.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.habitloop.challenge.domain.ChallengeVisibility;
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
class ChallengeRepositoryTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private ChallengeRepository challengeRepository;

    @Autowired
    private ChallengeParticipantRepository participantRepository;

    @Test
    void tenantScopedVisibilityDoesNotExposeAnotherTenantsChallenges() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        ChallengeEntity publicA = challengeRepository.saveAndFlush(new ChallengeEntity(
                tenantA,
                UUID.randomUUID(),
                "Tenant A public",
                null,
                ChallengeVisibility.PUBLIC,
                LocalDate.parse("2026-11-25"),
                LocalDate.parse("2026-12-01")));
        ChallengeEntity privateA = challengeRepository.saveAndFlush(new ChallengeEntity(
                tenantA,
                UUID.randomUUID(),
                "Tenant A private",
                null,
                ChallengeVisibility.PRIVATE,
                LocalDate.parse("2026-11-25"),
                LocalDate.parse("2026-12-01")));
        ChallengeEntity publicB = challengeRepository.saveAndFlush(new ChallengeEntity(
                tenantB,
                UUID.randomUUID(),
                "Tenant B public",
                null,
                ChallengeVisibility.PUBLIC,
                LocalDate.parse("2026-11-25"),
                LocalDate.parse("2026-12-01")));
        participantRepository.startMembership(
                tenantA, privateA.getId(), member, UUID.randomUUID(), Instant.now());

        assertThat(challengeRepository.findVisibleToUser(tenantA, member, ChallengeVisibility.PUBLIC))
                .extracting(ChallengeEntity::getId)
                .containsExactlyInAnyOrder(publicA.getId(), privateA.getId());
        assertThat(challengeRepository.findVisibleToUser(tenantB, member, ChallengeVisibility.PUBLIC))
                .extracting(ChallengeEntity::getId)
                .containsExactly(publicB.getId());
        assertThat(challengeRepository.findByIdAndTenantIdAndDeletedAtIsNull(publicA.getId(), tenantB)).isEmpty();

        assertThat(participantRepository.endMembership(
                        privateA.getId(), member, tenantA, Instant.now()))
                .isEqualTo(1);
        assertThat(challengeRepository.findVisibleToUser(tenantA, member, ChallengeVisibility.PUBLIC))
                .extracting(ChallengeEntity::getId)
                .containsExactly(publicA.getId());
    }
}
