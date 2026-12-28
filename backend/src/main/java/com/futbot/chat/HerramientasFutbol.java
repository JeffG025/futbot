package com.futbot.chat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.futbot.futbol.FootballDataProvider;
import com.futbot.futbol.FutbolApiException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

// Declaración y ejecución de las herramientas que Gemini puede invocar
@Component
public class HerramientasFutbol {

    private static final Logger log = LoggerFactory.getLogger(HerramientasFutbol.class);
    private static final DateTimeFormatter FECHA_LOCAL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final int MAX_PARTIDOS = 10;

    private static final Parametro COMPETICION = texto("competicion",
            "Código de competición, p. ej. PD, PL, SA, BL1, FL1, CL, BSA, MXA (Liga MX Apertura), MXC (Liga MX Clausura), MLS");
    private static final Parametro JORNADA = entero("jornada", "Número de jornada");
    private static final Parametro EQUIPO = texto("equipo", "Nombre de uno de los equipos del partido");
    private static final Parametro TEMPORADA = entero("temporada",
            "Año de inicio de la temporada (2024 = 2024-25). Omitir para la vigente.").opcional();
    private static final Parametro TEMPORADA_CERRADA = entero("temporada",
            "Año de inicio (2024 = 2024-25). Solo 2022, 2023 o 2024.").opcional();

    private final FootballDataProvider provider;
    private final ObjectMapper mapper;
    private final Clock reloj;
    private final List<Map<String, Object>> declaraciones = declarar();

    public HerramientasFutbol(FootballDataProvider provider, ObjectMapper mapper, Clock reloj) {
        this.provider = provider;
        this.mapper = mapper;
        this.reloj = reloj;
    }

    public String nombreProveedor() {
        return provider.nombre();
    }

    public List<Map<String, Object>> declaraciones() {
        return declaraciones;
    }

    private record Parametro(String nombre, String tipo, String descripcion, boolean obligatorio) {
        Parametro opcional() {
            return new Parametro(nombre, tipo, descripcion, false);
        }
    }

    private static Parametro texto(String nombre, String descripcion) {
        return new Parametro(nombre, "string", descripcion, true);
    }

    private static Parametro entero(String nombre, String descripcion) {
        return new Parametro(nombre, "integer", descripcion, true);
    }

    private static List<Map<String, Object>> declarar() {
        return List.of(
                herramienta("listar_competiciones",
                        "Lista las competiciones (ligas y copas) disponibles con su código."),
                herramienta("obtener_partidos",
                        "Partidos de una fecha concreta, con marcador y estado. Sin filtros devuelve los de hoy de todas las competiciones disponibles.",
                        texto("fecha", "Fecha en formato AAAA-MM-DD; si se omite, hoy").opcional(),
                        COMPETICION.opcional()),
                herramienta("obtener_partidos_jornada",
                        "Partidos (con marcador y estado) de una jornada concreta de una liga. Úsalo cuando pregunten 'cómo quedó la jornada N'.",
                        COMPETICION, JORNADA, TEMPORADA),
                herramienta("obtener_tabla",
                        "Tabla de posiciones de una liga. Con 'jornada' devuelve la tabla parcial hasta esa jornada (cómo iban en ese momento); sin ella, la tabla final/actual. El resultado indica la temporada y, si aplica, hasta qué jornada llega.",
                        COMPETICION, TEMPORADA,
                        entero("jornada", "Opcional: tabla hasta esa jornada (no todas las ligas lo permiten).").opcional()),
                herramienta("obtener_goleadores",
                        "Máximos goleadores de una competición. El resultado indica la temporada a la que corresponden los datos.",
                        COMPETICION, TEMPORADA),
                herramienta("obtener_asistencias",
                        "Ranking de máximos asistentes de una competición. No todos los proveedores lo publican; si falla, díselo al usuario.",
                        COMPETICION, TEMPORADA),
                herramienta("goles_de_partido",
                        "Quién anotó en el partido de un equipo en una jornada concreta (goleadores con minuto y tipo). Solo temporadas 2022-2024 de las ligas top y Liga MX.",
                        COMPETICION, JORNADA, EQUIPO, TEMPORADA_CERRADA),
                herramienta("obtener_alineaciones",
                        "Alineaciones (formación y once titular) del partido de un equipo en una jornada. Solo temporadas 2022-2024 de ligas top y Liga MX.",
                        COMPETICION, JORNADA, EQUIPO, TEMPORADA_CERRADA),
                herramienta("obtener_estadisticas_partido",
                        "Estadísticas de un partido (posesión, tiros, córners, faltas) del equipo en una jornada. Solo temporadas 2022-2024.",
                        COMPETICION, JORNADA, EQUIPO, TEMPORADA_CERRADA),
                herramienta("obtener_historial",
                        "Historial de enfrentamientos directos (head-to-head) entre dos equipos: últimos partidos entre ellos.",
                        texto("equipoA", "Primer equipo"), texto("equipoB", "Segundo equipo")),
                herramienta("obtener_plantilla",
                        "Plantilla de un equipo: jugadores con posición, dorsal y edad.",
                        texto("equipo", "Nombre del equipo")),
                herramienta("obtener_fichajes",
                        "Fichajes (altas y bajas) de un equipo: quién llegó y quién se fue.",
                        texto("equipo", "Nombre del equipo")),
                herramienta("obtener_estadisticas_jugador",
                        "Estadísticas de un jugador en una liga y temporada: partidos, minutos, goles, asistencias, tarjetas y valoración. Solo temporadas 2022-2024.",
                        texto("jugador", "Apellido o nombre del jugador"), COMPETICION, TEMPORADA_CERRADA),
                herramienta("buscar_equipo",
                        "Busca un equipo por nombre y devuelve su id numérico (necesario para partidos_de_equipo).",
                        texto("nombre", "Nombre o parte del nombre del equipo")),
                herramienta("partidos_de_equipo",
                        "Últimos resultados o próximos partidos de un equipo (usar el id de buscar_equipo).",
                        entero("equipo_id", "Id del equipo"),
                        new Parametro("proximos", "boolean", "true = próximos partidos, false = últimos resultados", true),
                        entero("limite", "Cuántos partidos, por defecto 5 y máximo 10").opcional()));
    }

    private static Map<String, Object> herramienta(String nombre, String descripcion, Parametro... parametros) {
        if (parametros.length == 0) {
            return Map.of("name", nombre, "description", descripcion);
        }
        Map<String, Object> propiedades = new LinkedHashMap<>();
        for (Parametro p : parametros) {
            propiedades.put(p.nombre(), Map.of("type", p.tipo(), "description", p.descripcion()));
        }
        List<String> obligatorios = List.of(parametros).stream()
                .filter(Parametro::obligatorio).map(Parametro::nombre).toList();
        Map<String, Object> esquema = obligatorios.isEmpty()
                ? Map.of("type", "object", "properties", propiedades)
                : Map.of("type", "object", "properties", propiedades, "required", obligatorios);
        return Map.of("name", nombre, "description", descripcion, "parameters", esquema);
    }

    // Ejecuta la herramienta y envuelve el resultado (o el error) para el functionResponse
    public Map<String, Object> ejecutar(String nombre, JsonNode args) {
        try {
            return Map.of("fuenteDatos", provider.nombre(), "resultado", conHoraLocal(consultar(nombre, args)));
        } catch (FutbolApiException e) {
            return Map.of("error", e.getMessage());
        } catch (DateTimeParseException e) {
            return Map.of("error", "La fecha debe tener el formato AAAA-MM-DD");
        } catch (RuntimeException e) {
            // El detalle técnico se queda en el registro: lo que se devuelva aquí lo puede leer el usuario
            log.error("Falló la herramienta {}", nombre, e);
            return Map.of("error", "No se pudo hacer la consulta");
        }
    }

    private Object consultar(String nombre, JsonNode args) {
        return switch (nombre) {
            case "listar_competiciones" -> provider.competiciones();
            case "obtener_partidos" -> provider.partidosPorFecha(fecha(args), opcional(args, "competicion"));
            case "obtener_partidos_jornada" -> provider.partidosPorJornada(
                    texto(args, "competicion"), numero(args, "jornada"), numeroOpcional(args, "temporada"));
            case "obtener_tabla" -> provider.tabla(
                    texto(args, "competicion"), numeroOpcional(args, "temporada"), numeroOpcional(args, "jornada"));
            case "obtener_goleadores" -> provider.goleadores(texto(args, "competicion"), numeroOpcional(args, "temporada"));
            case "obtener_asistencias" -> provider.asistencias(texto(args, "competicion"), numeroOpcional(args, "temporada"));
            case "goles_de_partido" -> provider.golesDePartido(texto(args, "competicion"),
                    numero(args, "jornada"), texto(args, "equipo"), numeroOpcional(args, "temporada"));
            case "obtener_alineaciones" -> provider.alineaciones(texto(args, "competicion"),
                    numero(args, "jornada"), texto(args, "equipo"), numeroOpcional(args, "temporada"));
            case "obtener_estadisticas_partido" -> provider.estadisticasPartido(texto(args, "competicion"),
                    numero(args, "jornada"), texto(args, "equipo"), numeroOpcional(args, "temporada"));
            case "obtener_historial" -> provider.historial(texto(args, "equipoA"), texto(args, "equipoB"));
            case "obtener_plantilla" -> provider.plantilla(texto(args, "equipo"));
            case "obtener_fichajes" -> provider.fichajes(texto(args, "equipo"));
            case "obtener_estadisticas_jugador" -> provider.estadisticasJugador(
                    texto(args, "jugador"), texto(args, "competicion"), numeroOpcional(args, "temporada"));
            case "buscar_equipo" -> provider.buscarEquipo(texto(args, "nombre"));
            case "partidos_de_equipo" -> provider.partidosDeEquipo(numero(args, "equipo_id"),
                    args.path("proximos").asBoolean(true), limite(args));
            default -> throw new FutbolApiException("Herramienta desconocida: " + nombre);
        };
    }

    private LocalDate fecha(JsonNode args) {
        String valor = opcional(args, "fecha");
        return valor != null ? LocalDate.parse(valor) : LocalDate.now(reloj);
    }

    private int limite(JsonNode args) {
        Integer pedido = numeroOpcional(args, "limite");
        return pedido == null ? 5 : Math.clamp(pedido, 1, MAX_PARTIDOS);
    }

    private static String texto(JsonNode args, String campo) {
        String valor = opcional(args, campo);
        if (valor == null) {
            throw new FutbolApiException("Falta el dato '%s' para hacer la consulta".formatted(campo));
        }
        return valor;
    }

    private static String opcional(JsonNode args, String campo) {
        String valor = args.path(campo).asString("").strip();
        return valor.isEmpty() ? null : valor;
    }

    private static int numero(JsonNode args, String campo) {
        Integer valor = numeroOpcional(args, campo);
        if (valor == null) {
            throw new FutbolApiException("Falta el dato '%s' para hacer la consulta".formatted(campo));
        }
        return valor;
    }

    // El modelo a veces manda los números como texto ("2024")
    private static Integer numeroOpcional(JsonNode args, String campo) {
        JsonNode valor = args.path(campo);
        if (valor.isNumber()) {
            return valor.asInt();
        }
        String texto = valor.asString("").strip();
        return texto.matches("\\d{1,9}") ? Integer.valueOf(texto) : null;
    }

    // Cambia la hora UTC de cada partido por la hora local del sitio, que es la que el usuario espera leer
    private JsonNode conHoraLocal(Object resultado) {
        JsonNode raiz = mapper.valueToTree(resultado);
        for (JsonNode nodo : raiz) {
            if (nodo instanceof ObjectNode partido && partido.has("fechaUtc")) {
                Instant inicio = Instant.parse(partido.remove("fechaUtc").asString());
                partido.put("fechaLocal", FECHA_LOCAL.format(inicio.atZone(reloj.getZone())));
            }
        }
        return raiz;
    }
}
