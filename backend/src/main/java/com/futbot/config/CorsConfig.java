package com.futbot.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// Orígenes externos autorizados a llamar la API; la demo servida por este mismo backend no lo necesita
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final List<String> origenes;

    public CorsConfig(@Value("${futbot.cors.origins:http://localhost:5175}") List<String> origenes) {
        this.origenes = origenes;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(origenes.toArray(String[]::new))
                .allowedMethods("GET", "POST");
    }
}
