package com.pragma.redis.domain.model;

import lombok.Builder;

import java.time.Instant;

@Builder(toBuilder = true)
public record DomainObject(
        String expiresIn,
        Instant expirationTime
) {
}
