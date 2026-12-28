package com.futbot.chat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.futbot.config.ClienteHttp;

import tools.jackson.databind.JsonNode;

// Llama al endpoint generateContent de la API de Gemini (REST, sin SDK)
@Component
public class GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

    // Google recomienda reintentar estos: saturación (503/529) y errores internos (500)
    private static final Set<Integer> REINTENTABLES = Set.of(500, 503, 529);
    private static final int MAX_INTENTOS = 3;
    private static final Duration ESPERA_LECTURA = Duration.ofSeconds(30);

    private final RestClient http;
    private final String modelo;
    private final long esperaBaseMs;

    public GeminiClient(
            @Value("${gemini.api.key:}") String apiKey,
            @Value("${gemini.model:gemini-flash-lite-latest}") String modelo,
            @Value("${gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl,
            @Value("${gemini.espera-reintento-ms:700}") long esperaBaseMs) {
        this.modelo = modelo;
        this.esperaBaseMs = esperaBaseMs;
        this.http = ClienteHttp.conEspera(ESPERA_LECTURA)
                .baseUrl(baseUrl)
                .defaultHeader("x-goog-api-key", apiKey)
                .build();
    }

    // Devuelve candidates[0].content (texto y/o functionCalls del modelo)
    public JsonNode generar(String systemPrompt, List<Map<String, Object>> contents,
            List<Map<String, Object>> declaracionesDeHerramientas) {
        Map<String, Object> body = Map.of(
                "system_instruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                "contents", contents,
                "tools", List.of(Map.of("functionDeclarations", declaracionesDeHerramientas)));

        for (int intento = 1;; intento++) {
            try {
                return contenido(http.post()
                        .uri("/models/{modelo}:generateContent", modelo)
                        .body(body)
                        .retrieve()
                        .body(JsonNode.class));
            } catch (RestClientResponseException e) {
                int estado = e.getStatusCode().value();
                log.warn("Gemini respondió {} (intento {})", estado, intento);
                if (!REINTENTABLES.contains(estado) || intento == MAX_INTENTOS) {
                    throw mensajeAmigable(e);
                }
                // Los errores transitorios de Google se reintentan con espera creciente
                esperar(esperaBaseMs * intento);
            } catch (ResourceAccessException e) {
                log.warn("Gemini no contestó a tiempo: {}", e.getClass().getSimpleName());
                throw new ChatException("El servicio de IA tardó demasiado en contestar. Inténtalo de nuevo.", e);
            }
        }
    }

    // Una respuesta sin partes (bloqueada o cortada) rompería el historial de la charla: se trata como error
    private JsonNode contenido(JsonNode respuesta) {
        JsonNode candidato = respuesta == null ? null : respuesta.path("candidates").path(0);
        if (candidato == null || candidato.path("content").path("parts").isEmpty()) {
            log.warn("Gemini no devolvió texto: {}", candidato == null ? "vacío" : candidato.path("finishReason").asString("sin motivo"));
            throw new ChatException("El asistente no generó una respuesta. Reformula la pregunta e inténtalo de nuevo.");
        }
        return candidato.path("content");
    }

    private void esperar(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ChatException("La consulta al asistente fue interrumpida.", e);
        }
    }

    // Mensajes para el usuario final: nunca se expone la respuesta cruda del proveedor de IA
    private ChatException mensajeAmigable(RestClientResponseException e) {
        return new ChatException(switch (e.getStatusCode().value()) {
            case 429 -> "El asistente alcanzó su límite de consultas por ahora. Inténtalo de nuevo en unos minutos.";
            case 401, 403 -> "El asistente no está configurado correctamente (credenciales del servicio de IA).";
            case 500, 503, 529 -> "El servicio de IA está ocupado en este momento. Inténtalo de nuevo en unos segundos.";
            default -> "El asistente no pudo procesar la pregunta en este momento. Inténtalo de nuevo.";
        }, e);
    }
}
