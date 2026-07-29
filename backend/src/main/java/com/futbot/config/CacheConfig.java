package com.futbot.config;

import java.time.Duration;
import java.util.List;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.benmanes.caffeine.cache.Caffeine;

// TTLs pensados para el límite de 10 req/min del free tier de football-data.org
@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    @Bean
    public CacheManager cacheManager() {
        SimpleCacheManager manager = new SimpleCacheManager();
        manager.setCaches(List.of(
                cache("partidos", Duration.ofMinutes(5), 500),
                cache("tablas", Duration.ofHours(1), 100),
                cache("goleadores", Duration.ofHours(1), 100)));
        return manager;
    }

    // Incluye clase y método en la clave para que dos métodos con los mismos argumentos
    // (p. ej. alineaciones vs estadísticas, o goleadores vs asistencias) no compartan entrada
    @Override
    public KeyGenerator keyGenerator() {
        return (target, method, params) -> {
            StringBuilder clave = new StringBuilder(target.getClass().getSimpleName())
                    .append('.').append(method.getName());
            for (Object p : params) {
                clave.append(':').append(p);
            }
            return clave.toString();
        };
    }

    private CaffeineCache cache(String nombre, Duration ttl, long maximo) {
        return new CaffeineCache(nombre,
                Caffeine.newBuilder().expireAfterWrite(ttl).maximumSize(maximo).build());
    }
}
