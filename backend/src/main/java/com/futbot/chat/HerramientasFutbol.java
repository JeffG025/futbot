package com.futbot.chat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.futbot.futbol.FootballDataProvider;

import tools.jackson.databind.JsonNode;

// Declaración y ejecución de las herramientas que Gemini puede invocar
@Component
public class HerramientasFutbol {

    private final FootballDataProvider provider;

    public HerramientasFutbol(FootballDataProvider provider) {
        this.provider = provider;
    }

    public String nombreProveedor() {
        return provider.nombre();
    }

    public List<Map<String, Object>> declaraciones() {
        return List.of(
                Map.of(
                        "name", "listar_competiciones",
                        "description", "Lista las competiciones (ligas y copas) disponibles con su código."),
                Map.of(
                        "name", "obtener_partidos",
                        "description", "Partidos de una fecha concreta, con marcador y estado. Sin filtros devuelve los de hoy de todas las competiciones disponibles.",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "fecha", Map.of("type", "string", "description", "Fecha en formato AAAA-MM-DD; si se omite, hoy"),
                                        "competicion", Map.of("type", "string", "description", "Código de competición, p. ej. PD, PL, BSA, CL")))),
                Map.of(
                        "name", "obtener_partidos_jornada",
                        "description", "Partidos (con marcador y estado) de una jornada concreta de una liga. Úsalo cuando pregunten 'cómo quedó la jornada N'.",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "competicion", Map.of("type", "string", "description", "Código de competición, p. ej. PD, PL, SA, BSA"),
                                        "jornada", Map.of("type", "integer", "description", "Número de jornada"),
                                        "temporada", Map.of("type", "integer", "description", "Año de inicio de la temporada. Omitir para la vigente.")),
                                "required", List.of("competicion", "jornada"))),
                Map.of(
                        "name", "obtener_tabla",
                        "description", "Tabla de posiciones de una liga. Con 'jornada' devuelve la tabla parcial hasta esa jornada (cómo iban en ese momento); sin ella, la tabla final/actual. El resultado indica la temporada y, si aplica, hasta qué jornada llega.",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "competicion", Map.of("type", "string", "description", "Código de competición, p. ej. PD, PL, BSA"),
                                        "temporada", Map.of("type", "integer", "description", "Año de inicio de la temporada (2008 = 2008-09). Omitir para la vigente. Las temporadas pasadas pueden requerir plan de pago."),
                                        "jornada", Map.of("type", "integer", "description", "Opcional: tabla hasta esa jornada (no todas las ligas lo permiten).")),
                                "required", List.of("competicion"))),
                Map.of(
                        "name", "obtener_goleadores",
                        "description", "Máximos goleadores de una competición. El resultado indica la temporada a la que corresponden los datos.",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "competicion", Map.of("type", "string", "description", "Código de competición, p. ej. PD, PL, BSA"),
                                        "temporada", Map.of("type", "integer", "description", "Año de inicio de la temporada (2008 = 2008-09). Omitir para la vigente. Las temporadas pasadas pueden requerir plan de pago.")),
                                "required", List.of("competicion"))),
                Map.of(
                        "name", "obtener_asistencias",
                        "description", "Ranking de máximos asistentes de una competición. No todos los proveedores lo publican; si falla, díselo al usuario.",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "competicion", Map.of("type", "string", "description", "Código de competición, p. ej. PD, PL, BSA"),
                                        "temporada", Map.of("type", "integer", "description", "Año de inicio de la temporada. Omitir para la vigente.")),
                                "required", List.of("competicion"))),
                Map.of(
                        "name", "goles_de_partido",
                        "description", "Quién anotó en el partido de un equipo en una jornada concreta (goleadores con minuto y tipo). Solo disponible para temporadas 2022-2024 de las ligas top y Liga MX.",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "competicion", Map.of("type", "string", "description", "Código de competición, p. ej. PD, PL, SA, MX"),
                                        "jornada", Map.of("type", "integer", "description", "Número de jornada"),
                                        "equipo", Map.of("type", "string", "description", "Nombre de uno de los equipos del partido"),
                                        "temporada", Map.of("type", "integer", "description", "Año de inicio (2024 = 2024-25). Solo 2022, 2023 o 2024.")),
                                "required", List.of("competicion", "jornada", "equipo"))),
                Map.of(
                        "name", "obtener_alineaciones",
                        "description", "Alineaciones (formación y once titular) del partido de un equipo en una jornada. Solo temporadas 2022-2024 de ligas top y Liga MX.",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "competicion", Map.of("type", "string", "description", "Código, p. ej. PD, PL, SA, MX"),
                                        "jornada", Map.of("type", "integer", "description", "Número de jornada"),
                                        "equipo", Map.of("type", "string", "description", "Nombre de uno de los equipos"),
                                        "temporada", Map.of("type", "integer", "description", "Año de inicio (2024 = 2024-25). Solo 2022-2024.")),
                                "required", List.of("competicion", "jornada", "equipo"))),
                Map.of(
                        "name", "obtener_estadisticas_partido",
                        "description", "Estadísticas de un partido (posesión, tiros, córners, faltas) del equipo en una jornada. Solo temporadas 2022-2024.",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "competicion", Map.of("type", "string", "description", "Código, p. ej. PD, PL, SA, MX"),
                                        "jornada", Map.of("type", "integer", "description", "Número de jornada"),
                                        "equipo", Map.of("type", "string", "description", "Nombre de uno de los equipos"),
                                        "temporada", Map.of("type", "integer", "description", "Año de inicio. Solo 2022-2024.")),
                                "required", List.of("competicion", "jornada", "equipo"))),
                Map.of(
                        "name", "obtener_historial",
                        "description", "Historial de enfrentamientos directos (head-to-head) entre dos equipos: últimos partidos entre ellos.",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "equipoA", Map.of("type", "string", "description", "Primer equipo"),
                                        "equipoB", Map.of("type", "string", "description", "Segundo equipo")),
                                "required", List.of("equipoA", "equipoB"))),
                Map.of(
                        "name", "obtener_plantilla",
                        "description", "Plantilla de un equipo: jugadores con posición, dorsal y edad.",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "equipo", Map.of("type", "string", "description", "Nombre del equipo")),
                                "required", List.of("equipo"))),
                Map.of(
                        "name", "obtener_fichajes",
                        "description", "Fichajes (altas y bajas) de un equipo: quién llegó y quién se fue.",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "equipo", Map.of("type", "string", "description", "Nombre del equipo")),
                                "required", List.of("equipo"))),
                Map.of(
                        "name", "obtener_estadisticas_jugador",
                        "description", "Estadísticas de un jugador en una liga y temporada: partidos, minutos, goles, asistencias, tarjetas y valoración. Solo temporadas 2022-2024.",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "jugador", Map.of("type", "string", "description", "Nombre del jugador"),
                                        "competicion", Map.of("type", "string", "description", "Código de la liga donde jugó, p. ej. PD, PL, MX"),
                                        "temporada", Map.of("type", "integer", "description", "Año de inicio (2024 = 2024-25). Solo 2022-2024.")),
                                "required", List.of("jugador", "competicion"))),
                Map.of(
                        "name", "buscar_equipo",
                        "description", "Busca un equipo por nombre y devuelve su id numérico (necesario para partidos_de_equipo).",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "nombre", Map.of("type", "string", "description", "Nombre o parte del nombre del equipo")),
                                "required", List.of("nombre"))),
                Map.of(
                        "name", "partidos_de_equipo",
                        "description", "Últimos resultados o próximos partidos de un equipo (usar el id de buscar_equipo).",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "equipo_id", Map.of("type", "integer", "description", "Id del equipo"),
                                        "proximos", Map.of("type", "boolean", "description", "true = próximos partidos, false = últimos resultados"),
                                        "limite", Map.of("type", "integer", "description", "Cuántos partidos, por defecto 5")),
                                "required", List.of("equipo_id", "proximos"))));
    }

    // Ejecuta la herramienta y envuelve el resultado (o el error) para el functionResponse
    public Map<String, Object> ejecutar(String nombre, JsonNode args) {
        try {
            return Map.of("fuenteDatos", provider.nombre(), "resultado", switch (nombre) {
                case "listar_competiciones" -> provider.competiciones();
                case "obtener_partidos" -> provider.partidosPorFecha(
                        args.path("fecha").isTextual() ? LocalDate.parse(args.path("fecha").asText()) : LocalDate.now(),
                        args.path("competicion").isTextual() ? args.path("competicion").asText() : null);
                case "obtener_partidos_jornada" -> provider.partidosPorJornada(
                        args.path("competicion").asText(), args.path("jornada").asInt(), temporada(args));
                case "obtener_tabla" -> provider.tabla(args.path("competicion").asText(), temporada(args), jornada(args));
                case "obtener_goleadores" -> provider.goleadores(args.path("competicion").asText(), temporada(args));
                case "obtener_asistencias" -> provider.asistencias(args.path("competicion").asText(), temporada(args));
                case "goles_de_partido" -> provider.golesDePartido(args.path("competicion").asText(),
                        args.path("jornada").asInt(), args.path("equipo").asText(), temporada(args));
                case "obtener_alineaciones" -> provider.alineaciones(args.path("competicion").asText(),
                        args.path("jornada").asInt(), args.path("equipo").asText(), temporada(args));
                case "obtener_estadisticas_partido" -> provider.estadisticasPartido(args.path("competicion").asText(),
                        args.path("jornada").asInt(), args.path("equipo").asText(), temporada(args));
                case "obtener_historial" -> provider.historial(args.path("equipoA").asText(), args.path("equipoB").asText());
                case "obtener_plantilla" -> provider.plantilla(args.path("equipo").asText());
                case "obtener_fichajes" -> provider.fichajes(args.path("equipo").asText());
                case "obtener_estadisticas_jugador" -> provider.estadisticasJugador(
                        args.path("jugador").asText(), args.path("competicion").asText(), temporada(args));
                case "buscar_equipo" -> provider.buscarEquipo(args.path("nombre").asText());
                case "partidos_de_equipo" -> provider.partidosDeEquipo(
                        args.path("equipo_id").asInt(),
                        args.path("proximos").asBoolean(true),
                        args.path("limite").isNumber() ? args.path("limite").asInt() : 5);
                default -> throw new IllegalArgumentException("Herramienta desconocida: " + nombre);
            });
        } catch (Exception e) {
            return Map.of("error", e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    private Integer temporada(JsonNode args) {
        return args.path("temporada").isNumber() ? args.path("temporada").asInt() : null;
    }

    private Integer jornada(JsonNode args) {
        return args.path("jornada").isNumber() ? args.path("jornada").asInt() : null;
    }
}
