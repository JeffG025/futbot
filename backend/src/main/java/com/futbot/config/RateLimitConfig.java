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

    private final int porMinuto;
    private final int porDia;

    public RateLimitConfig(
            @Value("${futbot.ratelimit.por-minuto:10}") int porMinuto,
            @Value("${futbot.ratelimit.por-dia:100}") int porDia) {
        this.porMinuto = porMinuto;
        this.porDia = porDia;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(new LimitadorPeticiones(porMinuto, porDia))
                .addPathPatterns("/api/**");
    }
}
