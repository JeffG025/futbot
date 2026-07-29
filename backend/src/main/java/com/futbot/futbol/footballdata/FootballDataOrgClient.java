package com.futbot.futbol.footballdata;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import tools.jackson.databind.JsonNode;
import com.futbot.futbol.FootballDataProvider;
import com.futbot.futbol.FutbolApiException;
import com.futbot.futbol.modelo.Competicion;
import com.futbot.futbol.modelo.Equipo;
import com.futbot.futbol.modelo.Goleador;
import com.futbot.futbol.modelo.ListaGoleadores;
import com.futbot.futbol.modelo.Partido;
import com.futbot.futbol.modelo.PosicionTabla;
import com.futbot.futbol.modelo.Tabla;

// Proveedor real: football-data.org v4 (free tier: ~12 ligas, 10 req/min)
@Component
@ConditionalOnExpression("'${futbol.provider:mock}' == 'footballdata' or '${futbol.provider:mock}' == 'combinado'")
public class FootballDataOrgClient implements FootballDataProvider {

    // Ligas del free tier usadas para armar el catálogo de equipos (búsqueda por nombre)
    private static final List<String> LIGAS_CATALOGO = List.of("PD", "PL", "SA", "BL1", "FL1");
    private static final Duration TTL_CATALOGO = Duration.ofHours(24);
    private static final int DIAS_VENTANA = 45;

    private final RestClient http;
    private final AtomicReference<CatalogoEquipos> catalogo = new AtomicReference<>();

    private record CatalogoEquipos(Instant creado, List<Equipo> equipos) {
    }

    public FootballDataOrgClient(
            @Value("${futbol.api.key:}") String apiKey,
            @Value("${futbol.api.base-url:https://api.football-data.org/v4}") String baseUrl) {
        if (apiKey.isBlank()) {
            throw new IllegalStateException(
                    "futbol.provider=footballdata requiere futbol.api.key en application-local.properties");
        }
        this.http = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("X-Auth-Token", apiKey)
                .build();
    }

    @Override
    public String nombre() {
        return "football-data.org";
    }

    @Override
    @Cacheable("tablas")
    public List<Competicion> competiciones() {
        JsonNode json = get("/competitions", "el catálogo de competiciones");
        List<Competicion> lista = new ArrayList<>();
        for (JsonNode c : json.path("competitions")) {
            // Solo las accesibles en el free tier
            if ("TIER_ONE".equals(c.path("plan").asText())) {
                lista.add(new Competicion(
                        c.path("code").asText(),
                        c.path("name").asText(),
                        c.path("area").path("name").asText(),
                        c.path("emblem").asText("")));
            }
        }
        return lista;
    }

    @Override
    @Cacheable("partidos")
    public List<Partido> partidosPorFecha(LocalDate fecha, String competicion) {
        String ruta = competicion == null || competicion.isBlank()
                ? "/matches?dateFrom=%s&dateTo=%s".formatted(fecha, fecha)
                : "/competitions/%s/matches?dateFrom=%s&dateTo=%s".formatted(competicion, fecha, fecha);
        return parsearPartidos(get(ruta, "los partidos del " + fecha));
    }

    @Override
    @Cacheable("partidos")
    public List<Partido> partidosPorJornada(String competicion, int jornada, Integer temporada) {
        String ruta = "/competitions/%s/matches?matchday=%d%s".formatted(
                competicion, jornada, temporada != null ? "&season=" + temporada : "");
        return parsearPartidos(get(ruta, "los partidos de la jornada %d de %s".formatted(jornada, competicion)));
    }

    @Override
    @Cacheable("tablas")
    public Tabla tabla(String competicion, Integer temporada, Integer jornada) {
        JsonNode json = get("/competitions/" + competicion + "/standings" + filtros(temporada, jornada),
                describir("la tabla de posiciones", competicion, temporada));
        List<PosicionTabla> filas = new ArrayList<>();
        for (JsonNode standing : json.path("standings")) {
            if (!"TOTAL".equals(standing.path("type").asText())) {
                continue;
            }
            for (JsonNode fila : standing.path("table")) {
                filas.add(new PosicionTabla(
                        fila.path("position").asInt(),
                        fila.path("team").path("shortName").asText(fila.path("team").path("name").asText()),
                        fila.path("playedGames").asInt(),
                        fila.path("won").asInt(),
                        fila.path("draw").asInt(),
                        fila.path("lost").asInt(),
                        fila.path("goalsFor").asInt(),
                        fila.path("goalsAgainst").asInt(),
                        fila.path("goalDifference").asInt(),
                        fila.path("points").asInt()));
            }
            break; // solo la tabla general
        }
        boolean conPartidosJugados = filas.stream().anyMatch(f -> f.jugados() > 0);
        return new Tabla(nombreCompeticion(json, competicion), etiquetaTemporada(json, conPartidosJugados), jornada, filas);
    }

    @Override
    @Cacheable("goleadores")
    public ListaGoleadores goleadores(String competicion, Integer temporada) {
        String filtro = filtroTemporada(temporada);
        String separador = filtro.isEmpty() ? "?" : "&";
        JsonNode json = get("/competitions/" + competicion + "/scorers" + filtro + separador + "limit=10",
                describir("los goleadores", competicion, temporada));
        List<Goleador> lista = new ArrayList<>();
        for (JsonNode s : json.path("scorers")) {
            lista.add(new Goleador(
                    s.path("player").path("name").asText(),
                    s.path("team").path("shortName").asText(s.path("team").path("name").asText()),
                    s.path("goals").asInt(),
                    s.path("assists").isNumber() ? s.path("assists").asInt() : null,
                    s.path("penalties").isNumber() ? s.path("penalties").asInt() : null));
        }
        return new ListaGoleadores(nombreCompeticion(json, competicion), etiquetaTemporada(json, !lista.isEmpty()), lista);
    }

    private String filtroTemporada(Integer temporada) {
        return temporada != null ? "?season=" + temporada : "";
    }

    // Arma "?season=X&matchday=Y" con solo los filtros presentes
    private String filtros(Integer temporada, Integer jornada) {
        StringBuilder qs = new StringBuilder();
        if (temporada != null) {
            qs.append("season=").append(temporada);
        }
        if (jornada != null) {
            if (qs.length() > 0) {
                qs.append("&");
            }
            qs.append("matchday=").append(jornada);
        }
        return qs.length() > 0 ? "?" + qs : "";
    }

    private String nombreCompeticion(JsonNode json, String codigo) {
        return json.path("competition").path("name").asText(codigo);
    }

    // Construye "2025-26" a partir de las fechas de la temporada devueltas por la API.
    // En pretemporada la API etiqueta con la temporada por comenzar aunque los datos sean de la anterior:
    // si hay resultados y la temporada aún no arranca, se corrige la etiqueta.
    private String etiquetaTemporada(JsonNode json, boolean hayDatos) {
        String inicio = json.path("season").path("startDate").asText("");
        String fin = json.path("season").path("endDate").asText("");
        if (inicio.length() < 4) {
            return "desconocida";
        }
        int anioInicio = Integer.parseInt(inicio.substring(0, 4));
        boolean aunNoComienza = LocalDate.parse(inicio).isAfter(LocalDate.now());
        if (hayDatos && aunNoComienza) {
            anioInicio--;
        }
        boolean cruzaAnios = fin.length() >= 4 && !fin.startsWith(String.valueOf(anioInicio));
        return cruzaAnios ? "%d-%02d".formatted(anioInicio, (anioInicio + 1) % 100) : String.valueOf(anioInicio);
    }

    @Override
    @Cacheable("partidos")
    public List<Partido> partidosDeEquipo(int equipoId, boolean proximos, int limite) {
        LocalDate hoy = LocalDate.now();
        String ruta = proximos
                ? "/teams/%d/matches?status=SCHEDULED&dateFrom=%s&dateTo=%s".formatted(equipoId, hoy, hoy.plusDays(DIAS_VENTANA))
                : "/teams/%d/matches?status=FINISHED&dateFrom=%s&dateTo=%s".formatted(equipoId, hoy.minusDays(DIAS_VENTANA), hoy);
        List<Partido> partidos = parsearPartidos(get(ruta, "los partidos de ese equipo"));
        if (!proximos) {
            // FINISHED llega en orden cronológico: los más recientes están al final
            partidos = partidos.reversed();
        }
        return partidos.size() > limite ? partidos.subList(0, limite) : partidos;
    }

    @Override
    public List<Equipo> buscarEquipo(String texto) {
        String buscado = FootballDataProvider.normalizar(texto);
        return catalogoEquipos().stream()
                .filter(e -> FootballDataProvider.normalizar(e.nombre()).contains(buscado)
                        || FootballDataProvider.normalizar(e.nombreCorto()).contains(buscado)
                        || FootballDataProvider.normalizar(e.siglas()).equals(buscado))
                .toList();
    }

    // Catálogo de equipos de las ligas principales, en memoria 24 h (5 requests por refresco)
    private List<Equipo> catalogoEquipos() {
        CatalogoEquipos actual = catalogo.get();
        if (actual != null && actual.creado().isAfter(Instant.now().minus(TTL_CATALOGO))) {
            return actual.equipos();
        }
        List<Equipo> equipos = new ArrayList<>();
        for (String liga : LIGAS_CATALOGO) {
            for (JsonNode e : get("/competitions/" + liga + "/teams", "el catálogo de equipos").path("teams")) {
                equipos.add(new Equipo(
                        e.path("id").asInt(),
                        e.path("name").asText(),
                        e.path("shortName").asText(""),
                        e.path("tla").asText(""),
                        e.path("crest").asText("")));
            }
        }
        catalogo.set(new CatalogoEquipos(Instant.now(), List.copyOf(equipos)));
        return catalogo.get().equipos();
    }

    private List<Partido> parsearPartidos(JsonNode json) {
        List<Partido> lista = new ArrayList<>();
        for (JsonNode m : json.path("matches")) {
            JsonNode marcador = m.path("score").path("fullTime");
            lista.add(new Partido(
                    m.path("id").asLong(),
                    Instant.parse(m.path("utcDate").asText()),
                    m.path("competition").path("name").asText(""),
                    m.path("matchday").isNumber() ? m.path("matchday").asInt() : null,
                    m.path("homeTeam").path("shortName").asText(m.path("homeTeam").path("name").asText()),
                    m.path("awayTeam").path("shortName").asText(m.path("awayTeam").path("name").asText()),
                    marcador.path("home").isNumber() ? marcador.path("home").asInt() : null,
                    marcador.path("away").isNumber() ? marcador.path("away").asInt() : null,
                    m.path("status").asText()));
        }
        return lista;
    }

    // "descripcion" es texto para el usuario final: los mensajes de error nunca exponen rutas internas
    private JsonNode get(String ruta, String descripcion) {
        try {
            return http.get().uri(ruta).retrieve().body(JsonNode.class);
        } catch (RestClientResponseException e) {
            throw new FutbolApiException(switch (e.getStatusCode().value()) {
                case 429 -> "Se alcanzó el límite de consultas por minuto del proveedor de datos; vuelve a intentarlo en un momento";
                case 403 -> "El plan de datos actual no da acceso a %s. Solo incluye las temporadas más recientes; las anteriores requieren un plan de pago"
                        .formatted(descripcion);
                case 404 -> "El proveedor de datos no tiene información de %s".formatted(descripcion);
                default -> "El proveedor de datos falló al consultar %s".formatted(descripcion);
            }, e);
        } catch (Exception e) {
            throw new FutbolApiException("No se pudo consultar el proveedor de datos para %s".formatted(descripcion), e);
        }
    }

    private String describir(String que, String competicion, Integer temporada) {
        return temporada != null
                ? "%s de %s en la temporada %d".formatted(que, competicion, temporada)
                : "%s de %s".formatted(que, competicion);
    }
}
