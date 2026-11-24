package com.habitloop.user.application;

public record TokenResponse(String accessToken, long expiresIn) {
}
