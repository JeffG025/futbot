package com.futbot.chat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import tools.jackson.databind.JsonNode;

// Llama al endpoint generateContent de la API de Gemini (REST, sin SDK)
@Component
public class GeminiClient {

    // Google recomienda reintentar estos: saturación (503/529) y errores internos (500)
    private static final Set<Integer> REINTENTABLES = Set.of(500, 503, 529);
    private static final int MAX_INTENTOS = 3;
    private static final long ESPERA_BASE_MS = 700;

    private final RestClient http;
    private final String modelo;

    public GeminiClient(
            @Value("${gemini.api.key:}") String apiKey,
            @Value("${gemini.model:gemini-flash-lite-latest}") String modelo,
            @Value("${gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl) {
        this.modelo = modelo;
        this.http = RestClient.builder()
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

        RestClientResponseException ultimoError = null;
        for (int intento = 1; intento <= MAX_INTENTOS; intento++) {
            try {
                JsonNode respuesta = http.post()
                        .uri("/models/{modelo}:generateContent", modelo)
                        .body(body)
                        .retrieve()
                        .body(JsonNode.class);
                JsonNode content = respuesta.path("candidates").path(0).path("content");
                if (content.isMissingNode()) {
                    throw new ChatException("El asistente no generó una respuesta. Reformula la pregunta e inténtalo de nuevo.");
                }
                return content;
            } catch (RestClientResponseException e) {
                ultimoError = e;
                // Los errores transitorios de Google se reintentan con espera creciente
                if (REINTENTABLES.contains(e.getStatusCode().value()) && intento < MAX_INTENTOS) {
                    esperar(ESPERA_BASE_MS * intento);
                    continue;
                }
                throw mensajeAmigable(e);
            }
        }
        throw mensajeAmigable(ultimoError);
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
