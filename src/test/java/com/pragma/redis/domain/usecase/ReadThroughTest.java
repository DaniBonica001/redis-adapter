package com.pragma.redis.domain.usecase;

import com.pragma.redis.domain.model.DomainObject;
import com.pragma.redis.domain.model.ports.CacheGateway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class ReadThroughTest {

  @Mock
  private CacheGateway cacheGateway;

  @InjectMocks
  private ReadThrough readThrough;

  @Test
  void shouldDelegateToCacheGatewayAndReturnCachedInfo() {
    String key = "14878745";
    DomainObject expected =
      DomainObject.builder()
        .expiresIn("3600")
        .expirationTime(Instant.parse("2025-11-13T20:07:33.265Z"))
        .build();

    when(cacheGateway.getReadThrough(key)).thenReturn(Mono.just(expected));

    Mono<DomainObject> result = readThrough.getCachedInfo(key);

    StepVerifier.create(result)
      .expectNext(expected)
      .verifyComplete();

    verify(cacheGateway).getReadThrough(key);
    verifyNoMoreInteractions(cacheGateway);
  }
}
