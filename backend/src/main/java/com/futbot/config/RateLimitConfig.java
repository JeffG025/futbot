package com.futbot.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// Activo por defecto; se apaga con futbot.ratelimit.enabled=false
@Configuration
@ConditionalOnProperty(name = "futbot.ratelimit.enabled", havingValue = "true", matchIfMissing = true)
public class RateLimitConfig implements WebMvcConfigurer {

    private final LimitadorPeticiones limitador;

    public RateLimitConfig(
            @Value("${futbot.ratelimit.por-minuto:10}") int porMinuto,
            @Value("${futbot.ratelimit.por-dia:100}") int porDia,
            @Value("${futbot.ratelimit.total-dia:500}") int totalDia,
            @Value("${futbot.ratelimit.proxies-confiables:0}") int proxiesConfiables) {
        this.limitador = new LimitadorPeticiones(porMinuto, porDia, totalDia, proxiesConfiables);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(limitador).addPathPatterns("/api/**");
    }
}
