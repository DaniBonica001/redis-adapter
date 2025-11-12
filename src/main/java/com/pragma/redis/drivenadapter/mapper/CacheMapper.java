package com.pragma.redis.drivenadapter.mapper;


import com.pragma.redis.domain.model.DomainObject;
import com.pragma.redis.drivenadapter.dto.CachedInfo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.mapstruct.factory.Mappers;

import java.time.Instant;

@Mapper
public interface CacheMapper {

    CacheMapper MAPPER = Mappers.getMapper(CacheMapper.class);

    @Mapping(source = "expirationTime", target = "expirationTime", qualifiedByName = "longToInstant")
    DomainObject toDomainObject(CachedInfo cachedTokenInfo);

    @Mapping(target = "expirationTime", source = ".", qualifiedByName = "mapExpirationTime")
    CachedInfo toCachedInfo(DomainObject domainObject);

    @Named("longToInstant")
    default Instant mapLongToInstant(long epochSecond) {
        return Instant.ofEpochMilli(epochSecond);
    }

    @Named("mapExpirationTime")
    default Long mapExpirationTime(DomainObject domainObject) {
        return Instant.now().plusSeconds(Long.parseLong(domainObject.expiresIn())).toEpochMilli();
    }


}
