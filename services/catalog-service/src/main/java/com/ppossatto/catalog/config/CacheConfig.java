package com.ppossatto.catalog.config;

import com.ppossatto.catalog.adapter.in.error.ErrorReporter;
import com.ppossatto.catalog.domain.model.ShownCategory;
import io.lettuce.core.ClientOptions.DisconnectedBehavior;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

/** Caches in Valkey (ADR 0019). They are optional: without Valkey, everything comes from the database. */
@Configuration(proxyBeanMethods = false)
@EnableCaching
public class CacheConfig {

    @Bean
    RedisCacheManagerBuilderCustomizer caches(RedisConnectionFactory connections) {
        JavaType shownCategories =
                JsonMapper.shared().getTypeFactory().constructCollectionType(List.class, ShownCategory.class);
        return caches -> caches
                // By default Spring writes and deletes in the background: a failure would be lost
                .cacheWriter(RedisCacheWriter.create(connections, writer -> writer.immediateWrites(true)))
                // Only the caches of this list exist: a wrong name is an error
                .disableCreateOnMissingCache()
                .withCacheConfiguration("categories", cache(Duration.ofMinutes(5), shownCategories));
    }

    /** One JSON type per cache. The other services use the same Valkey, so the keys start with the service. */
    private static RedisCacheConfiguration cache(Duration timeToLive, JavaType type) {
        return RedisCacheConfiguration.defaultCacheConfig()
                .prefixCacheNameWith("catalog:")
                .entryTtl(timeToLive)
                .serializeValuesWith(SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(type)));
    }

    /** Without connection a command fails at once, instead of waiting for the timeout. */
    @Bean
    LettuceClientOptionsBuilderCustomizer failFastWithoutValkey() {
        return options -> options.disconnectedBehavior(DisconnectedBehavior.REJECT_COMMANDS);
    }

    /** A failure of the cache is reported, but the request goes on. */
    @Bean
    CachingConfigurer cacheErrors(ErrorReporter errors) {
        return new CachingConfigurer() {
            @Override
            public CacheErrorHandler errorHandler() {
                return new CacheFailures(errors);
            }
        };
    }
}
