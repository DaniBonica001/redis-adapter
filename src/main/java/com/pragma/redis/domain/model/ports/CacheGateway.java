package com.pragma.redis.domain.model.ports;

import com.pragma.redis.domain.model.DomainObject;
import reactor.core.publisher.Mono;

public interface CacheGateway {

    Mono<DomainObject> saveInfo(DomainObject information, String key);

    Mono<DomainObject> getCacheAside(String key);

    Mono<DomainObject> getReadThrough(String key);

}
