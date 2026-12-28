package com.futbot.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Reloj en la zona del sitio: "hoy" no debe cambiar a media tarde porque el servidor esté en UTC
@Configuration
public class RelojConfig {

    @Bean
    public Clock reloj(@Value("${futbot.zona-horaria:America/Mexico_City}") String zona) {
        return Clock.system(ZoneId.of(zona));
    }
}
