package com.habitloop.integration.application;

public interface ActivityOwnershipVerifier {

    void verifyOwnership(String activityId, String accessToken);
}
