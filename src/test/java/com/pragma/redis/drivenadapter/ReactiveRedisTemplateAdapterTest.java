package com.pragma.redis.drivenadapter;

import com.pragma.redis.domain.model.DomainObject;
import com.pragma.redis.domain.model.ports.DatabasePort;
import com.pragma.redis.drivenadapter.dto.CachedInfo;
import com.pragma.redis.drivenadapter.mapper.CacheMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.reactivecommons.utils.ObjectMapperImp;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReactiveRedisTemplateAdapterTest {

  @Mock
  private ReactiveRedisConnectionFactory connectionFactory;

  @Mock
  private ReactiveRedisTemplate<String, CachedInfo> reactiveRedisTemplate;

  @Mock
  private ReactiveValueOperations<String, CachedInfo> reactiveValueOperations;

  @Mock
  private DatabasePort databasePort;

  private ReactiveRedisTemplateAdapter reactiveRedisTemplateAdapter;

  @BeforeEach
  void setUp() {
    lenient().when(reactiveRedisTemplate.opsForValue()).thenReturn(reactiveValueOperations);

    reactiveRedisTemplateAdapter = new ReactiveRedisTemplateAdapter(connectionFactory, new ObjectMapperImp(),
      10000, true, databasePort);

    ReflectionTestUtils.setField(reactiveRedisTemplateAdapter, "template", reactiveRedisTemplate);
  }

  @Test
  void shouldSaveInfoInCache(){
    when(reactiveValueOperations.set(any(),any(), any()))
      .thenReturn(Mono.just(true));

    DomainObject domainObject = buildDomainObject();

    Mono<DomainObject> monoResult = reactiveRedisTemplateAdapter.saveInfo(domainObject, "14878745");

    StepVerifier.create(monoResult)
      .consumeNextWith(result -> {
        assertEquals(result.expiresIn(),domainObject.expiresIn());
      })
      .verifyComplete();
  }

  @Test
  void shouldReturnsErrorWhenSavingInCache(){
    when(reactiveValueOperations.set(anyString(), any()))
      .thenReturn(Mono.error(new RuntimeException("Error")));

    Mono<DomainObject> monoResult = reactiveRedisTemplateAdapter.saveInfo(buildDomainObject(),
      "14878745");

    StepVerifier.create(monoResult)
      .expectError(RuntimeException.class)
      .verify();
  }

  @Nested
  class CacheAside {

    @Test
    void shouldReturnsEmptyWhenCacheDisabled(){
      reactiveRedisTemplateAdapter = new ReactiveRedisTemplateAdapter(connectionFactory, new ObjectMapperImp(), 10000, false, databasePort);

      StepVerifier.create(reactiveRedisTemplateAdapter.saveInfo(buildDomainObject(), "1111"))
        .expectNextCount(0)
        .verifyComplete();

      StepVerifier.create(reactiveRedisTemplateAdapter.getCacheAside("1111"))
        .expectNextCount(0)
        .verifyComplete();
    }

    @Test
    void shouldReturnInfoByKeyFromCache(){

      CachedInfo info = CachedInfo.builder()
        .expiresIn("3600")
        .expirationTime(Instant.now().toEpochMilli())
        .build();

      DomainObject model = CacheMapper.MAPPER.toDomainObject(info);

      when(reactiveRedisTemplate.opsForValue().get(anyString()))
        .thenReturn(Mono.just(info));

      Mono<DomainObject> monoResult = reactiveRedisTemplateAdapter.getCacheAside("14878745");

      StepVerifier.create(monoResult)
        .expectNext(model)
        .verifyComplete();
    }

  }

  @Nested
  class ReadThrough {
    @Test
    void shouldReturnsInfoFromDBWhenCacheDisabled(){
      reactiveRedisTemplateAdapter = new ReactiveRedisTemplateAdapter(connectionFactory, new ObjectMapperImp(), 10000, false, databasePort);

      CachedInfo info = CachedInfo.builder()
        .expiresIn("3600")
        .expirationTime(Instant.now().toEpochMilli())
        .build();

      DomainObject model = CacheMapper.MAPPER.toDomainObject(info);

      when(databasePort.get(anyString()))
        .thenReturn(Mono.just(model));

      Mono<DomainObject> monoResult = reactiveRedisTemplateAdapter.getReadThrough("14878745");

      StepVerifier.create(monoResult)
        .expectNext(model)
        .verifyComplete();

      verify(databasePort).get(anyString());
      verifyNoInteractions(reactiveRedisTemplate);

    }

    @Test
    void shouldReturnInfoByKeyFromCache(){

      CachedInfo info = CachedInfo.builder()
        .expiresIn("3600")
        .expirationTime(Instant.now().toEpochMilli())
        .build();

      DomainObject model = CacheMapper.MAPPER.toDomainObject(info);

      when(reactiveRedisTemplate.opsForValue().get(anyString()))
        .thenReturn(Mono.just(info));

      Mono<DomainObject> monoResult = reactiveRedisTemplateAdapter.getReadThrough("14878745");

      StepVerifier.create(monoResult)
        .expectNext(model)
        .verifyComplete();

      verifyNoInteractions(databasePort);

    }

    @Test
    void shouldGetFromDBSaveAndReturnInfoByKeyFromCache(){

      DomainObject model = buildDomainObject();

      when(reactiveRedisTemplate.opsForValue().get(anyString()))
        .thenReturn(Mono.empty());

      when(databasePort.get(anyString()))
        .thenReturn(Mono.just(model));

      when(reactiveValueOperations.set(any(),any(), any()))
        .thenReturn(Mono.just(true));

      Mono<DomainObject> monoResult = reactiveRedisTemplateAdapter.getReadThrough("14878745");

      StepVerifier.create(monoResult)
        .consumeNextWith(result -> {
          assertEquals(result.expiresIn(),model.expiresIn());
        })
        .verifyComplete();

      verify(reactiveValueOperations).get("14878745");
      verify(databasePort).get(anyString());
      verify(reactiveValueOperations).set(eq("14878745"), any(CachedInfo.class), any());

    }
  }

  private DomainObject buildDomainObject() {
    return DomainObject.builder()
      .expiresIn("3600")
      .build();
  }
}
