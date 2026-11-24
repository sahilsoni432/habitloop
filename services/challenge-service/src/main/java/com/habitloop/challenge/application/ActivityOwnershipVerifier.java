package com.habitloop.challenge.application;

public interface ActivityOwnershipVerifier {

    void verifyOwnership(String activityId, String accessToken);
}
