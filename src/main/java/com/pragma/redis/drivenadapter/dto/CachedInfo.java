package com.pragma.redis.drivenadapter.dto;

import lombok.Builder;


@Builder(toBuilder = true)
public record CachedInfo(
        String expiresIn,
        long expirationTime
) {
}
