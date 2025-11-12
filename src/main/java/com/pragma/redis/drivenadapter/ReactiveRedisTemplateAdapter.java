package com.pragma.redis.drivenadapter;

import com.pragma.redis.domain.model.DomainObject;
import com.pragma.redis.domain.model.ports.CacheGateway;
import com.pragma.redis.domain.model.ports.DatabasePort;
import com.pragma.redis.drivenadapter.dto.CachedInfo;
import com.pragma.redis.drivenadapter.helper.ReactiveTemplateAdapterOperations;
import com.pragma.redis.drivenadapter.mapper.CacheMapper;
import com.pragma.redis.drivenadapter.util.Constant;
import lombok.extern.slf4j.Slf4j;
import org.reactivecommons.utils.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import static net.logstash.logback.argument.StructuredArguments.kv;


@Slf4j
@Component
public class ReactiveRedisTemplateAdapter extends ReactiveTemplateAdapterOperations<CachedInfo, String, CachedInfo> implements CacheGateway {

    private final long defaultExpirationTime;
    private final Boolean enableCache;
    private final DatabasePort databasePort;


    public ReactiveRedisTemplateAdapter(ReactiveRedisConnectionFactory connectionFactory, ObjectMapper mapper,
                                        @Value("${adapter.redis.expiration-time}") long defaultExpirationTime,
                                        @Value("${adapter.redis.enabled}") Boolean enableCache, DatabasePort databasePort) {
        super(connectionFactory, mapper, d -> mapper.map(d, CachedInfo.class));
        this.defaultExpirationTime = defaultExpirationTime;
        this.enableCache = enableCache;
        this.databasePort = databasePort;
    }


    @Override
    public Mono<DomainObject> saveInfo(DomainObject domainObject, String key) {
        return Boolean.TRUE.equals(enableCache) ?
                save(domainObject,key) :
                Mono.empty();
    }

    private Mono<DomainObject> save(DomainObject domainObject, String key) {
        return Mono.defer(() ->
                save(key, CacheMapper.MAPPER.toCachedInfo(domainObject), defaultExpirationTime)
                        .map(CacheMapper.MAPPER::toDomainObject)
                        .doOnSubscribe(s -> log.info(Constant.MSG_SAVING_CACHE,
                                kv(Constant.STRING_KEY, key)))
                        .doOnSuccess(data -> log.info(Constant.MSG_SAVING_CACHE_SUCCESS))
                        .doOnError(error -> log.error(Constant.MSG_SAVING_CACHE_ERROR, error))
        );
    }


    @Override
    public Mono<DomainObject> getCacheAside(String key) {
        return Boolean.TRUE.equals(enableCache) ?
                get(key) :
                Mono.empty();
    }

    @Override
    public Mono<DomainObject> getReadThrough(String key) {
        return Boolean.TRUE.equals(enableCache)
                ? get(key)
                .switchIfEmpty(
                        Mono.defer(() ->
                                databasePort.get(key)
                                        .flatMap(value -> save(value, key))
                        )
                )
                : databasePort.get(key);

    }

    private Mono<DomainObject> get(String key){
        return Mono.defer(() ->
                findById(key)
                        .map(CacheMapper.MAPPER::toDomainObject)
                        .doOnSubscribe(s -> log.info(Constant.MSG_QUERYING_CACHE))
                        .doOnSuccess(data -> log.info(Constant.MSG_QUERYING_CACHE_SUCCESS))
                        .doOnError(error -> log.error(Constant.MSG_QUERYING_CACHE_ERROR, error))
                        .onErrorResume(error -> Mono.empty())
        );
    }

}
