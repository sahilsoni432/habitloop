package com.habitloop.user.api;

import com.habitloop.common.security.TenantContext;
import com.habitloop.user.application.UpdateProfileRequest;
import com.habitloop.user.application.UserProfileResponse;
import com.habitloop.user.application.UserProfileService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me")
public class UserController {

    private final TenantContext tenantContext;
    private final UserProfileService userProfileService;

    public UserController(TenantContext tenantContext, UserProfileService userProfileService) {
        this.tenantContext = tenantContext;
        this.userProfileService = userProfileService;
    }

    @Operation(summary = "Get the authenticated user's profile")
    @GetMapping
    public UserProfileResponse getProfile() {
        return userProfileService.getProfile(tenantContext.tenantId(), tenantContext.userId());
    }

    @Operation(summary = "Update the authenticated user's profile")
    @PutMapping
    public UserProfileResponse updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        return userProfileService.updateProfile(tenantContext.tenantId(), tenantContext.userId(), request);
    }
}
