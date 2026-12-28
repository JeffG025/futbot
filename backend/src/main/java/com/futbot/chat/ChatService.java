package com.futbot.chat;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

// Orquesta la conversación: Gemini decide, las herramientas consultan datos, Gemini redacta
@Service
public class ChatService {

    private static final int MAX_ITERACIONES = 5;
    private static final int MAX_CONSULTAS = 8;
    private static final int MAX_HISTORIAL = 30;

    private final GeminiClient gemini;
    private final HerramientasFutbol herramientas;
    private final ObjectMapper mapper;
    private final Clock reloj;

    // Las charlas olvidadas se borran solas: sin tope, la memoria crece con cada visita
    private final Cache<String, Sesion> sesiones = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(30))
            .maximumSize(2_000)
            .build();

    private static class Sesion {
        private List<Map<String, Object>> historial = List.of();
    }

    public ChatService(GeminiClient gemini, HerramientasFutbol herramientas, ObjectMapper mapper, Clock reloj) {
        this.gemini = gemini;
        this.herramientas = herramientas;
        this.mapper = mapper;
        this.reloj = reloj;
    }

    public RespuestaChat conversar(String sesionId, String mensaje) {
        Sesion sesion = sesiones.get(sesionId, id -> new Sesion());
        synchronized (sesion) {
            // Se trabaja en una copia: si algo falla a medias, la charla queda como estaba
            List<Map<String, Object>> historial = new ArrayList<>(sesion.historial);
            historial.add(Map.of("role", "user", "parts", List.of(Map.of("text", mensaje))));
            RespuestaChat respuesta = responder(historial);
            podar(historial);
            sesion.historial = historial;
            return respuesta;
        }
    }

    private RespuestaChat responder(List<Map<String, Object>> historial) {
        List<Consulta> consultas = new ArrayList<>();
        for (int i = 0; i < MAX_ITERACIONES; i++) {
            JsonNode content = gemini.generar(systemPrompt(), historial, herramientas.declaraciones());
            historial.add(aMapa(content));

            List<Map<String, Object>> resultados = new ArrayList<>();
            for (JsonNode parte : content.path("parts")) {
                if (parte.has("functionCall")) {
                    resultados.add(consultar(parte.path("functionCall"), consultas));
                }
            }
            if (resultados.isEmpty()) {
                return new RespuestaChat(extraerTexto(content), List.copyOf(consultas));
            }
            historial.add(Map.of("role", "user", "parts", resultados));
        }
        String aviso = "No pude completar la consulta con los datos disponibles. ¿Puedes reformular la pregunta?";
        historial.add(Map.of("role", "model", "parts", List.of(Map.of("text", aviso))));
        return new RespuestaChat(aviso, List.copyOf(consultas));
    }

    // Ejecuta una llamada del modelo; el tope evita que una sola pregunta se acabe la cuota del día
    private Map<String, Object> consultar(JsonNode llamada, List<Consulta> consultas) {
        String nombre = llamada.path("name").asString("");
        Map<String, Object> resultado;
        if (consultas.size() < MAX_CONSULTAS) {
            resultado = herramientas.ejecutar(nombre, llamada.path("args"));
            consultas.add(new Consulta(nombre, aMapa(llamada.path("args")), !resultado.containsKey("error")));
        } else {
            resultado = Map.of("error", "Ya se hicieron muchas consultas para esta pregunta: responde con lo que tengas");
        }
        return Map.of("functionResponse", Map.of("name", nombre, "response", resultado));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> aMapa(JsonNode nodo) {
        return nodo.isObject() ? mapper.convertValue(nodo, Map.class) : Map.of();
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
                - Para los últimos o próximos partidos de un equipo, primero usa buscar_equipo para obtener su id.
                - Cuando pregunten "cómo quedó la jornada N" (o la fecha/fecha N) de una liga, muestra DOS cosas: \
                los partidos de esa jornada con sus marcadores (obtener_partidos_jornada) y la tabla tal como \
                iba hasta esa jornada (obtener_tabla con el parámetro jornada). MX, MXA, MXC y MLS no tienen \
                tabla parcial: ahí muestra solo los partidos.
                - La Liga MX juega DOS torneos por temporada, con las mismas jornadas: MXA es el Apertura \
                (julio a diciembre) y MXC el Clausura (enero a mayo). Usa el código del torneo que pidan y di \
                siempre de cuál hablas; si no lo dicen, muestra los dos o pregunta.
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
                - Las fechas de los partidos ya vienen en la hora local del sitio (%s): no las conviertas.

                Honestidad sobre los datos (crítico):
                - Las tablas y goleadores vienen con un campo "temporada". Menciónala SIEMPRE al dar esos \
                datos (p. ej. "en la temporada 2025-26...").
                - Si las filas de una tabla traen "grupo", son tablas distintas: preséntalas por separado.
                - Si te piden una temporada concreta, pásala en el parámetro "temporada" de la herramienta. \
                Inténtalo siempre antes de decir que no puedes: las temporadas recientes suelen estar \
                disponibles y solo las antiguas están restringidas.
                - NUNCA inventes explicaciones sobre de dónde salen los datos, qué contiene el plan \
                contratado o por qué falta algo. Si una herramienta falla, reporta lo que dijo el campo \
                "error"; si devuelve una lista vacía, di que no hay datos para esa consulta.
                - Si los datos que recibes son de una temporada distinta a la que te pidieron, dilo con \
                claridad y no los presentes como si fueran los solicitados.
                - Responde breve y claro. Usa listas o líneas cortas para marcadores y tablas; no uses tablas \
                markdown ni encabezados.

                IDIOMA / LANGUAGE (la regla más importante): contesta en el idioma de la última pregunta.
                - Pregunta en español: toda la respuesta en español.
                - Question in English: the whole answer in English; translate the data and error messages.
                El nombre de una liga o de un equipo no indica el idioma de la pregunta.
                """.formatted(LocalDate.now(reloj), reloj.getZone());
    }

    private String extraerTexto(JsonNode content) {
        StringBuilder texto = new StringBuilder();
        for (JsonNode parte : content.path("parts")) {
            // Las partes marcadas como "thought" son el razonamiento del modelo, no la respuesta
            if (parte.has("text") && !parte.path("thought").asBoolean(false)) {
                texto.append(parte.path("text").asString(""));
            }
        }
        if (texto.toString().isBlank()) {
            throw new ChatException("El asistente no generó una respuesta. Reformula la pregunta e inténtalo de nuevo.");
        }
        return texto.toString().strip();
    }

    // Limita el historial y garantiza que arranque en un mensaje de usuario con texto
    private void podar(List<Map<String, Object>> historial) {
        while (historial.size() > MAX_HISTORIAL) {
            historial.removeFirst();
        }
        while (!historial.isEmpty() && !esUsuarioConTexto(historial.getFirst())) {
            historial.removeFirst();
        }
    }

    private boolean esUsuarioConTexto(Map<String, Object> content) {
        return "user".equals(content.get("role"))
                && content.get("parts") instanceof List<?> partes && !partes.isEmpty()
                && partes.getFirst() instanceof Map<?, ?> parte && parte.containsKey("text");
    }
}
