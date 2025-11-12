package com.pragma.redis.drivenadapter.dto;

import lombok.Builder;

import java.time.Instant;

@Builder(toBuilder = true)
public record CachedInfo(
        String expiresIn,
        Instant expirationTime
) {
}
