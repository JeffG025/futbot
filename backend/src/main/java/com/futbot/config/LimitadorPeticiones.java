package com.futbot.config;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.HandlerInterceptor;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Corta abusos por IP para proteger las cuotas gratuitas de Gemini y de las APIs de fútbol
public class LimitadorPeticiones implements HandlerInterceptor {

    private final Cache<String, AtomicInteger> porMinuto = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(1)).maximumSize(10_000).build();
    private final Cache<String, AtomicInteger> porDia = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofHours(24)).maximumSize(10_000).build();

    private final int limiteMinuto;
    private final int limiteDia;

    public LimitadorPeticiones(int limiteMinuto, int limiteDia) {
        this.limiteMinuto = limiteMinuto;
        this.limiteDia = limiteDia;
    }

    @Override
    public boolean preHandle(HttpServletRequest peticion, HttpServletResponse respuesta, Object handler)
            throws IOException {
        String ip = ipCliente(peticion);
        if (porMinuto.get(ip, k -> new AtomicInteger()).incrementAndGet() > limiteMinuto) {
            rechazar(respuesta, "Vas muy rápido: espera un minuto antes de preguntar de nuevo.");
            return false;
        }
        if (porDia.get(ip, k -> new AtomicInteger()).incrementAndGet() > limiteDia) {
            rechazar(respuesta, "Alcanzaste el límite de preguntas de esta demo por hoy. Vuelve mañana.");
            return false;
        }
        return true;
    }

    // Detrás de un proxy o CDN la IP real viene en X-Forwarded-For
    private String ipCliente(HttpServletRequest peticion) {
        String reenviada = peticion.getHeader("X-Forwarded-For");
        if (reenviada != null && !reenviada.isBlank()) {
            return reenviada.split(",")[0].strip();
        }
        return peticion.getRemoteAddr();
    }

    private void rechazar(HttpServletResponse respuesta, String mensaje) throws IOException {
        respuesta.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        respuesta.setContentType("application/json;charset=UTF-8");
        respuesta.getWriter().write("{\"error\":\"%s\"}".formatted(mensaje));
    }
}
