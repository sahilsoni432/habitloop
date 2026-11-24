package com.habitloop.user.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.habitloop.user.infrastructure.persistence.TenantEntity;
import com.habitloop.user.infrastructure.persistence.TenantRepository;
import com.habitloop.user.infrastructure.persistence.UserEntity;
import com.habitloop.user.infrastructure.persistence.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private TenantRepository tenantRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtEncoder jwtEncoder;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(tenantRepository, userRepository, passwordEncoder, jwtEncoder);
        lenient().when(jwtEncoder.encode(any(JwtEncoderParameters.class))).thenAnswer(invocation -> {
            JwtEncoderParameters parameters = invocation.getArgument(0);
            return Jwt.withTokenValue("signed-token")
                    .header("alg", "HS256")
                    .claims(claims -> claims.putAll(parameters.getClaims().getClaims()))
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .build();
        });
    }

    @Test
    void signupCreatesTenantAndHashesPasswordThenIssuesOneHourJwt() {
        TenantEntity tenant = new TenantEntity("HabitLoop", "habitloop");
        when(tenantRepository.findBySlug("habitloop")).thenReturn(Optional.empty());
        when(tenantRepository.saveAndFlush(any(TenantEntity.class))).thenReturn(tenant);
        when(userRepository.existsByTenantIdAndEmail(tenant.getId(), "person@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TokenResponse response = authService.signup(new SignupRequest(
                "HabitLoop", "HabitLoop", "Person@Example.com", "password123", "Person", "UTC"));

        assertThat(response.accessToken()).isEqualTo("signed-token");
        assertThat(response.expiresIn()).isEqualTo(3600);
        ArgumentCaptor<UserEntity> userCaptor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        UserEntity savedUser = userCaptor.getValue();
        assertThat(savedUser.getTenant()).isSameAs(tenant);
        assertThat(savedUser.getEmail()).isEqualTo("person@example.com");
        assertThat(savedUser.getPasswordHash()).isNotEqualTo("password123");
        assertThat(passwordEncoder.matches("password123", savedUser.getPasswordHash())).isTrue();

        ArgumentCaptor<JwtEncoderParameters> jwtCaptor = ArgumentCaptor.forClass(JwtEncoderParameters.class);
        verify(jwtEncoder).encode(jwtCaptor.capture());
        assertThat(jwtCaptor.getValue().getJwsHeader().getAlgorithm().getName()).isEqualTo("HS256");
        assertThat(jwtCaptor.getValue().getClaims().getSubject()).isEqualTo(savedUser.getId().toString());
        String tenantClaim = jwtCaptor.getValue().getClaims().getClaim("tenant_id");
        Object rolesClaim = jwtCaptor.getValue().getClaims().getClaim("roles");
        assertThat(tenantClaim).isEqualTo(tenant.getId().toString());
        assertThat(rolesClaim).isEqualTo(java.util.List.of("USER"));
    }

    @Test
    void signupJoinsExistingTenantAndRejectsDuplicateEmail() {
        TenantEntity tenant = new TenantEntity("Existing", "existing");
        when(tenantRepository.findBySlug("existing")).thenReturn(Optional.of(tenant));
        when(userRepository.existsByTenantIdAndEmail(tenant.getId(), "person@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.signup(new SignupRequest(
                "existing", null, "person@example.com", "password123", "Person", "UTC")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception -> assertThat(((ResponseStatusException) exception).getStatusCode())
                        .isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void signupMapsDatabaseUniquenessRaceToConflict() {
        when(tenantRepository.findBySlug("new-tenant")).thenReturn(Optional.empty());
        when(tenantRepository.saveAndFlush(any(TenantEntity.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate tenant slug"));

        assertThatThrownBy(() -> authService.signup(new SignupRequest(
                "new-tenant", "New tenant", "person@example.com", "password123", "Person", "UTC")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception -> {
                    ResponseStatusException statusException = (ResponseStatusException) exception;
                    assertThat(statusException.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(statusException.getReason()).isEqualTo("Account or tenant already exists.");
                });
    }

    @Test
    void loginIssuesTokenForCorrectCredentials() {
        TenantEntity tenant = new TenantEntity("Existing", "existing");
        UserEntity user = new UserEntity(tenant, "person@example.com",
                passwordEncoder.encode("password123"), "Person", "UTC");
        when(tenantRepository.findBySlug("existing")).thenReturn(Optional.of(tenant));
        when(userRepository.findByTenantIdAndEmail(tenant.getId(), "person@example.com"))
                .thenReturn(Optional.of(user));

        TokenResponse response = authService.login(new LoginRequest(
                "existing", "Person@Example.com", "password123"));

        assertThat(response.accessToken()).isEqualTo("signed-token");
        assertThat(response.expiresIn()).isEqualTo(3600);
    }

    @Test
    void loginUsesGenericUnauthorizedForBadCredentials() {
        when(tenantRepository.findBySlug("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest(
                "missing", "person@example.com", "wrong-password")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception -> {
                    ResponseStatusException statusException = (ResponseStatusException) exception;
                    assertThat(statusException.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(statusException.getReason()).isEqualTo("Invalid credentials.");
                });
    }
}
