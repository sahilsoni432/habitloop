package com.habitloop.user.application;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

import com.habitloop.user.infrastructure.persistence.TenantEntity;
import com.habitloop.user.infrastructure.persistence.TenantRepository;
import com.habitloop.user.infrastructure.persistence.UserEntity;
import com.habitloop.user.infrastructure.persistence.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

    private static final long TOKEN_LIFETIME_SECONDS = 3600;

    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;

    public AuthService(
            TenantRepository tenantRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder) {
        this.tenantRepository = tenantRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
    }

    @Transactional
    public TokenResponse signup(SignupRequest request) {
        try {
            String slug = request.tenantSlug().trim().toLowerCase(Locale.ROOT);
            String email = request.email().trim().toLowerCase(Locale.ROOT);
            validateTimezone(request.timezone());

            TenantEntity tenant = tenantRepository.findBySlug(slug).orElseGet(
                    () -> tenantRepository.saveAndFlush(new TenantEntity(
                            request.tenantName() == null || request.tenantName().isBlank()
                                    ? slug
                                    : request.tenantName().trim(),
                            slug)));
            if (userRepository.existsByTenantIdAndEmail(tenant.getId(), email)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
            }

            UserEntity user = userRepository.saveAndFlush(new UserEntity(
                    tenant,
                    email,
                    passwordEncoder.encode(request.password()),
                    request.displayName().trim(),
                    request.timezone().trim()));
            return issueToken(user);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account or tenant already exists.", exception);
        }
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        String slug = request.tenantSlug().trim().toLowerCase(Locale.ROOT);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        UserEntity user = tenantRepository.findBySlug(slug)
                .flatMap(tenant -> userRepository.findByTenantIdAndEmail(tenant.getId(), email))
                .orElseThrow(this::invalidCredentials);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }
        return issueToken(user);
    }

    private TokenResponse issueToken(UserEntity user) {
        Instant issuedAt = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(TOKEN_LIFETIME_SECONDS))
                .claim("tenant_id", user.getTenant().getId().toString())
                .claim("roles", List.of("USER"))
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new TokenResponse(token, TOKEN_LIFETIME_SECONDS);
    }

    private void validateTimezone(String timezone) {
        try {
            ZoneId.of(timezone.trim());
        } catch (DateTimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Timezone must be a valid IANA timezone.");
        }
    }

    private ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials.");
    }
}
