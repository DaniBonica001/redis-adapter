package com.pragma.redis.domain.usecase;

import com.pragma.redis.domain.model.DomainObject;
import com.pragma.redis.domain.model.ports.CacheGateway;
import com.pragma.redis.domain.model.ports.DatabasePort;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;

import static reactor.core.scheduler.Schedulers.boundedElastic;

@RequiredArgsConstructor
public class CacheAside {
    private final CacheGateway cacheGateway;
    private final DatabasePort databasePort;

    private Mono<DomainObject> getCachedInfo(String key){
        return cacheGateway.getCacheAside(key)
                .flatMap(cachedInfo -> shouldRefreshToken(cachedInfo)?
                        databasePort.get(key) :
                        Mono.just(cachedInfo))
                .switchIfEmpty(Mono.defer(() -> databasePort.get(key))
                        .doOnSuccess(cachedInfo -> cacheGateway.saveInfo(cachedInfo, key)
                                .subscribeOn(boundedElastic())
                                .subscribe())

                );
    }

    public boolean shouldRefreshToken(DomainObject domainObject) {
        return Instant.now().isAfter(domainObject.expirationTime().minus(Duration.ofMinutes(5)));
    }

}
