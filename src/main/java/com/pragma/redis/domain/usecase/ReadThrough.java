package com.pragma.redis.domain.usecase;

import com.pragma.redis.domain.model.DomainObject;
import com.pragma.redis.domain.model.ports.CacheGateway;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

@RequiredArgsConstructor
public class ReadThrough {
    private final CacheGateway cacheGateway;

    private Mono<DomainObject> getCachedInfo(String key){
        return cacheGateway.getReadThrough(key);
    }
}
