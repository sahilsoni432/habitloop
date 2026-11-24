package com.habitloop.user.application;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.UUID;

import com.habitloop.user.infrastructure.persistence.UserEntity;
import com.habitloop.user.infrastructure.persistence.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserProfileService {

    private final UserRepository userRepository;

    public UserProfileService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID tenantId, String userId) {
        return toResponse(findUser(tenantId, userId));
    }

    @Transactional
    public UserProfileResponse updateProfile(UUID tenantId, String userId, UpdateProfileRequest request) {
        try {
            ZoneId.of(request.timezone().trim());
        } catch (DateTimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Timezone must be a valid IANA timezone.");
        }
        UserEntity user = findUser(tenantId, userId);
        user.updateProfile(request.displayName().trim(), request.timezone().trim());
        return toResponse(user);
    }

    private UserEntity findUser(UUID tenantId, String userId) {
        UUID id;
        try {
            id = UUID.fromString(userId);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User profile not found.");
        }
        return userRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User profile not found."));
    }

    private UserProfileResponse toResponse(UserEntity user) {
        return new UserProfileResponse(
                user.getId(),
                user.getTenant().getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getTimezone(),
                user.getCreatedAt());
    }
}
