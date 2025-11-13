package com.pragma.redis.domain.usecase;

import com.pragma.redis.domain.model.DomainObject;
import com.pragma.redis.domain.model.ports.CacheGateway;
import com.pragma.redis.domain.model.ports.DatabasePort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CacheAsideTest {

  @Mock
  private CacheGateway cacheGateway;

  @Mock
  private DatabasePort databasePort;

  @InjectMocks
  private CacheAside cacheAside;

  private static final String KEY = "14878745";

  @Test
  void shouldReturnValueFromCacheWhenNotExpired() {
    DomainObject cached = DomainObject.builder()
      .expiresIn("3600")
      .expirationTime(Instant.now().plus(Duration.ofMinutes(10)))
      .build();

    when(cacheGateway.getCacheAside(KEY)).thenReturn(Mono.just(cached));

    Mono<DomainObject> result = cacheAside.getCachedInfo(KEY);

    StepVerifier.create(result)
      .expectNext(cached)
      .verifyComplete();

    verify(cacheGateway).getCacheAside(KEY);
    verifyNoInteractions(databasePort);
  }

  @Test
  void shouldRefreshWhenTokenIsAboutToExpire() {
    DomainObject cached = DomainObject.builder()
      .expiresIn("3600")
      .expirationTime(Instant.now().plus(Duration.ofMinutes(3)))
      .build();

    DomainObject fromDB = DomainObject.builder()
      .expiresIn("7200")
      .expirationTime(Instant.now().plus(Duration.ofHours(2)))
      .build();

    when(cacheGateway.getCacheAside(KEY)).thenReturn(Mono.just(cached));
    when(databasePort.get(KEY)).thenReturn(Mono.just(fromDB));

    Mono<DomainObject> result = cacheAside.getCachedInfo(KEY);

    StepVerifier.create(result)
      .expectNext(fromDB)
      .verifyComplete();

    verify(cacheGateway).getCacheAside(KEY);
    verify(databasePort).get(KEY);
    verify(cacheGateway, never()).saveInfo(any(), anyString());
  }

  @Test
  void shouldGetFromDBSaveInCacheAndReturnWhenCacheMiss() {
    when(cacheGateway.getCacheAside(KEY)).thenReturn(Mono.empty());

    DomainObject fromDB = DomainObject.builder()
      .expiresIn("3600")
      .expirationTime(Instant.now().plus(Duration.ofHours(1)))
      .build();

    when(databasePort.get(KEY)).thenReturn(Mono.just(fromDB));
    when(cacheGateway.saveInfo(fromDB, KEY)).thenReturn(Mono.empty());

    Mono<DomainObject> result = cacheAside.getCachedInfo(KEY);

    StepVerifier.create(result)
      .expectNext(fromDB)
      .verifyComplete();

    verify(cacheGateway).getCacheAside(KEY);
    verify(databasePort).get(KEY);
    verify(cacheGateway).saveInfo(fromDB, KEY);
  }
}
