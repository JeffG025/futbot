package com.futbot.chat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

// Orquesta la conversación: Gemini decide, las herramientas consultan datos, Gemini redacta
@Service
public class ChatService {

    private static final int MAX_ITERACIONES = 5;
    private static final int MAX_HISTORIAL = 30;

    private final GeminiClient gemini;
    private final HerramientasFutbol herramientas;
    private final ObjectMapper mapper;
    private final Map<String, List<Map<String, Object>>> sesiones = new ConcurrentHashMap<>();

    public ChatService(GeminiClient gemini, HerramientasFutbol herramientas, ObjectMapper mapper) {
        this.gemini = gemini;
        this.herramientas = herramientas;
        this.mapper = mapper;
    }

    public String conversar(String sesionId, String mensaje) {
        List<Map<String, Object>> contents = sesiones.computeIfAbsent(sesionId, id -> new ArrayList<>());
        synchronized (contents) {
            contents.add(Map.of("role", "user", "parts", List.of(Map.of("text", mensaje))));

            for (int i = 0; i < MAX_ITERACIONES; i++) {
                JsonNode content = gemini.generar(systemPrompt(), contents, herramientas.declaraciones());
                contents.add(mapper.convertValue(content, Map.class));

                List<JsonNode> llamadas = new ArrayList<>();
                for (JsonNode parte : content.path("parts")) {
                    if (parte.has("functionCall")) {
                        llamadas.add(parte.path("functionCall"));
                    }
                }

                if (llamadas.isEmpty()) {
                    podar(contents);
                    return extraerTexto(content);
                }

                List<Map<String, Object>> respuestas = new ArrayList<>();
                for (JsonNode llamada : llamadas) {
                    String nombre = llamada.path("name").asText();
                    respuestas.add(Map.of("functionResponse", Map.of(
                            "name", nombre,
                            "response", herramientas.ejecutar(nombre, llamada.path("args")))));
                }
                contents.add(Map.of("role", "user", "parts", respuestas));
            }
            podar(contents);
            return "No pude completar la consulta con los datos disponibles. ¿Puedes reformular la pregunta?";
        }
    }

    private String systemPrompt() {
        return """
                Eres FutBot, un asistente experto en fútbol integrado como widget en una página web \
                de estadísticas, partidos y resultados.

                Reglas:
                - Respondes SOLO temas de fútbol. Si preguntan otra cosa, recházalo amablemente en una \
                línea y ofrece ayudar con fútbol.
                - Para cualquier dato concreto (resultados, marcadores, tablas, goleadores, calendarios) \
                usa SIEMPRE las herramientas; nunca inventes cifras ni respondas de memoria.
                - Para preguntas sobre un equipo concreto, primero usa buscar_equipo para obtener su id.
                - Cuando pregunten "cómo quedó la jornada N" (o la fecha/fecha N) de una liga, muestra DOS cosas: \
                los partidos de esa jornada con sus marcadores (obtener_partidos_jornada) y la tabla tal como \
                iba hasta esa jornada (obtener_tabla con el parámetro jornada). Si la tabla parcial no está \
                disponible para esa liga, muestra al menos los partidos y acláralo.
                - Para "quién metió gol" en el partido de un equipo en una jornada, usa goles_de_partido. Solo \
                cubre temporadas 2022-2024; si piden la temporada actual, aclara que ese detalle solo está \
                disponible para temporadas recientes ya cerradas (2022-2024).
                - Otras herramientas de detalle (solo 2022-2024): obtener_alineaciones (formación y once de un \
                partido), obtener_estadisticas_partido (posesión, tiros), obtener_historial (head-to-head entre \
                dos equipos), obtener_plantilla (jugadores de un equipo), obtener_fichajes (altas y bajas), \
                obtener_estadisticas_jugador (goles/minutos/tarjetas de un jugador en una liga y temporada; \
                necesita la liga donde jugó). Si alguna falla porque la liga o temporada no está cubierta, dilo \
                con honestidad.
                - Hoy es %s. Las ligas europeas están fuera de temporada entre junio y agosto.

                Honestidad sobre los datos (crítico):
                - Las tablas y goleadores vienen con un campo "temporada". Menciónala SIEMPRE al dar esos \
                datos (p. ej. "en la temporada 2025-26...").
                - Si te piden una temporada concreta, pásala en el parámetro "temporada" de la herramienta. \
                Inténtalo siempre antes de decir que no puedes: las temporadas recientes suelen estar \
                disponibles y solo las antiguas están restringidas.
                - NUNCA inventes explicaciones sobre de dónde salen los datos, qué contiene el plan \
                contratado o por qué falta algo. Si una herramienta falla, reporta literalmente lo que dijo \
                el campo "error"; si devuelve una lista vacía, di que no hay datos para esa consulta.
                - Si los datos que recibes son de una temporada distinta a la que te pidieron, dilo con \
                claridad y no los presentes como si fueran los solicitados.
                - Responde en el idioma del usuario (por defecto español), breve y claro. Usa listas o \
                líneas cortas para marcadores y tablas; no uses tablas markdown complejas.
                """.formatted(LocalDate.now());
    }

    private String extraerTexto(JsonNode content) {
        StringBuilder texto = new StringBuilder();
        for (JsonNode parte : content.path("parts")) {
            if (parte.has("text")) {
                texto.append(parte.path("text").asText());
            }
        }
        return texto.isEmpty() ? "(sin respuesta)" : texto.toString().strip();
    }

    // Limita el historial y garantiza que arranque en un mensaje de usuario con texto
    private void podar(List<Map<String, Object>> contents) {
        while (contents.size() > MAX_HISTORIAL) {
            contents.removeFirst();
        }
        while (!contents.isEmpty() && !esUsuarioConTexto(contents.getFirst())) {
            contents.removeFirst();
        }
    }

    @SuppressWarnings("unchecked")
    private boolean esUsuarioConTexto(Map<String, Object> content) {
        if (!"user".equals(content.get("role"))) {
            return false;
        }
        Object parts = content.get("parts");
        if (parts instanceof List<?> lista && !lista.isEmpty() && lista.getFirst() instanceof Map<?, ?> parte) {
            return parte.containsKey("text");
        }
        return false;
    }
}
