package com.futbot.config;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.HandlerInterceptor;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Corta abusos por IP y en total para proteger las cuotas de Gemini y de las APIs de fútbol
public class LimitadorPeticiones implements HandlerInterceptor {

    private static final String TODOS = "*";

    private final Cache<String, AtomicInteger> porMinuto = contador(Duration.ofMinutes(1));
    private final Cache<String, AtomicInteger> porDia = contador(Duration.ofHours(24));
    private final Cache<String, AtomicInteger> total = contador(Duration.ofHours(24));

    private final int limiteMinuto;
    private final int limiteDia;
    private final int limiteTotal;
    private final int proxiesConfiables;

    public LimitadorPeticiones(int limiteMinuto, int limiteDia, int limiteTotal, int proxiesConfiables) {
        this.limiteMinuto = limiteMinuto;
        this.limiteDia = limiteDia;
        this.limiteTotal = limiteTotal;
        this.proxiesConfiables = proxiesConfiables;
    }

    @Override
    public boolean preHandle(HttpServletRequest peticion, HttpServletResponse respuesta, Object handler)
            throws IOException {
        // El navegador manda un OPTIONS antes de cada pregunta desde otro dominio: no es una pregunta
        if (HttpMethod.OPTIONS.matches(peticion.getMethod())) {
            return true;
        }
        String ip = ipCliente(peticion);
        if (sumar(porMinuto, ip) > limiteMinuto) {
            return rechazar(respuesta, "Vas muy rápido: espera un minuto antes de preguntar de nuevo.");
        }
        if (sumar(porDia, ip) > limiteDia) {
            return rechazar(respuesta, "Alcanzaste el límite de preguntas por hoy. Vuelve mañana.");
        }
        if (sumar(total, TODOS) > limiteTotal) {
            return rechazar(respuesta, "El asistente ya contestó todas las preguntas de hoy. Vuelve mañana.");
        }
        return true;
    }

    // X-Forwarded-For lo puede escribir cualquiera: solo cuenta lo que agregaron los proxies propios, desde la derecha
    private String ipCliente(HttpServletRequest peticion) {
        String reenviada = peticion.getHeader("X-Forwarded-For");
        if (proxiesConfiables > 0 && reenviada != null) {
            List<String> saltos = Stream.of(reenviada.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList();
            if (saltos.size() >= proxiesConfiables) {
                return saltos.get(saltos.size() - proxiesConfiables);
            }
        }
        return peticion.getRemoteAddr();
    }

    private static Cache<String, AtomicInteger> contador(Duration ventana) {
        return Caffeine.newBuilder().expireAfterWrite(ventana).maximumSize(10_000).build();
    }

    private static int sumar(Cache<String, AtomicInteger> cuentas, String clave) {
        return cuentas.get(clave, k -> new AtomicInteger()).incrementAndGet();
    }

    private static boolean rechazar(HttpServletResponse respuesta, String mensaje) throws IOException {
        respuesta.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        respuesta.setContentType("application/json;charset=UTF-8");
        respuesta.getWriter().write("{\"error\":\"%s\"}".formatted(mensaje));
        return false;
    }
}
