package com.pragma.redis.domain.model.ports;

import com.pragma.redis.domain.model.DomainObject;
import reactor.core.publisher.Mono;

public interface DatabasePort {
    Mono<DomainObject> get(String key);
}
