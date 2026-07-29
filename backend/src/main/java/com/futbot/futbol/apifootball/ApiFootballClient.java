package com.futbot.futbol.apifootball;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.futbot.futbol.FootballDataProvider;
import com.futbot.futbol.FutbolApiException;
import com.futbot.futbol.modelo.Alineacion;
import com.futbot.futbol.modelo.AlineacionesPartido;
import com.futbot.futbol.modelo.Competicion;
import com.futbot.futbol.modelo.Equipo;
import com.futbot.futbol.modelo.EstadisticaPartido;
import com.futbot.futbol.modelo.EstadisticasJugador;
import com.futbot.futbol.modelo.EstadisticasPartido;
import com.futbot.futbol.modelo.Fichaje;
import com.futbot.futbol.modelo.GolPartido;
import com.futbot.futbol.modelo.GolesPartido;
import com.futbot.futbol.modelo.Goleador;
import com.futbot.futbol.modelo.JugadorPlantilla;
import com.futbot.futbol.modelo.ListaGoleadores;
import com.futbot.futbol.modelo.Partido;
import com.futbot.futbol.modelo.Plantilla;
import com.futbot.futbol.modelo.PosicionTabla;
import com.futbot.futbol.modelo.Tabla;

import tools.jackson.databind.JsonNode;

// Proveedor API-Football v3 (api-sports.io): 1000+ ligas incl. Liga MX.
// Plan free: 100 req/día y solo temporadas 2022-2024 (futbol.apifootball.season)
@Component
@ConditionalOnExpression("'${futbol.provider:mock}' == 'apifootball' or '${futbol.provider:mock}' == 'combinado'")
public class ApiFootballClient implements FootballDataProvider {

    private record Liga(String codigo, int id, String nombre, String pais) {
    }

    private static final List<Liga> LIGAS = List.of(
            new Liga("MX", 262, "Liga MX", "México"),
            new Liga("PL", 39, "Premier League", "Inglaterra"),
            new Liga("PD", 140, "La Liga", "España"),
            new Liga("SA", 135, "Serie A", "Italia"),
            new Liga("BL1", 78, "Bundesliga", "Alemania"),
            new Liga("FL1", 61, "Ligue 1", "Francia"),
            new Liga("CL", 2, "UEFA Champions League", "Europa"),
            new Liga("BSA", 71, "Brasileirão Serie A", "Brasil"),
            new Liga("MLS", 253, "MLS", "Estados Unidos"));

    private static final Pattern NUMERO_FINAL = Pattern.compile("(\\d+)\\s*$");

    // Palabras genéricas que no distinguen a un equipo (evitan casar "Real Sociedad" con "Real Madrid")
    private static final Set<String> RELLENO = Set.of("real", "club", "cf", "fc", "cd", "ud", "sd", "rc", "de", "the");

    private final RestClient http;
    private final int season;

    public ApiFootballClient(
            @Value("${futbol.apifootball.key:}") String apiKey,
            @Value("${futbol.apifootball.season:2024}") int season,
            @Value("${futbol.apifootball.base-url:https://v3.football.api-sports.io}") String baseUrl) {
        if (apiKey.isBlank()) {
            throw new IllegalStateException(
                    "futbol.provider=apifootball requiere futbol.apifootball.key en application-local.properties");
        }
        this.season = season;
        this.http = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("x-apisports-key", apiKey)
                .build();
    }

    @Override
    public String nombre() {
        return "API-Football (datos de la temporada %d)".formatted(season);
    }

    @Override
    public List<Competicion> competiciones() {
        return LIGAS.stream()
                .map(l -> new Competicion(l.codigo(), l.nombre(), l.pais(), ""))
                .toList();
    }

    @Override
    @Cacheable("partidos")
    public List<Partido> partidosPorFecha(LocalDate fecha, String competicion) {
        String ruta = competicion == null || competicion.isBlank()
                ? "/fixtures?date=%s".formatted(fecha)
                : "/fixtures?date=%s&league=%d&season=%d".formatted(fecha, ligaId(competicion), season);
        return parsearFixtures(get(ruta));
    }

    // El free tier de API-Football no expone la temporada completa por jornada de forma barata:
    // se traen todos los partidos de la temporada (1 request cacheado) y se filtran por número de ronda
    @Override
    @Cacheable("partidos")
    public List<Partido> partidosPorJornada(String competicion, int jornada, Integer temporada) {
        int anio = temporada != null ? temporada : season;
        List<Partido> temporadaCompleta = parsearFixtures(
                get("/fixtures?league=%d&season=%d".formatted(ligaId(competicion), anio)));
        return temporadaCompleta.stream()
                .filter(p -> p.jornada() != null && p.jornada() == jornada)
                .toList();
    }

    @Override
    @Cacheable("tablas")
    public Tabla tabla(String competicion, Integer temporada, Integer jornada) {
        if (jornada != null) {
            throw new FutbolApiException(
                    "El proveedor de datos de esta liga solo entrega la tabla final de la temporada, no la tabla parcial hasta una jornada concreta");
        }
        int anio = temporada != null ? temporada : season;
        JsonNode json = get("/standings?league=%d&season=%d".formatted(ligaId(competicion), anio));
        List<PosicionTabla> filas = new ArrayList<>();
        JsonNode grupos = json.path("response").path(0).path("league").path("standings");
        for (JsonNode fila : grupos.path(0)) {
            JsonNode todo = fila.path("all");
            filas.add(new PosicionTabla(
                    fila.path("rank").asInt(),
                    fila.path("team").path("name").asText(),
                    todo.path("played").asInt(),
                    todo.path("win").asInt(),
                    todo.path("draw").asInt(),
                    todo.path("lose").asInt(),
                    todo.path("goals").path("for").asInt(),
                    todo.path("goals").path("against").asInt(),
                    fila.path("goalsDiff").asInt(),
                    fila.path("points").asInt()));
        }
        return new Tabla(nombreLiga(competicion), String.valueOf(anio), null, filas);
    }

    @Override
    @Cacheable("goleadores")
    public ListaGoleadores asistencias(String competicion, Integer temporada) {
        return ranking("/players/topassists", competicion, temporada);
    }

    @Override
    @Cacheable("goleadores")
    public ListaGoleadores goleadores(String competicion, Integer temporada) {
        return ranking("/players/topscorers", competicion, temporada);
    }

    private ListaGoleadores ranking(String endpoint, String competicion, Integer temporada) {
        int anio = temporada != null ? temporada : season;
        JsonNode json = get("%s?league=%d&season=%d".formatted(endpoint, ligaId(competicion), anio));
        List<Goleador> lista = new ArrayList<>();
        for (JsonNode s : json.path("response")) {
            JsonNode stats = s.path("statistics").path(0);
            lista.add(new Goleador(
                    s.path("player").path("name").asText(),
                    stats.path("team").path("name").asText(),
                    stats.path("goals").path("total").asInt(),
                    stats.path("goals").path("assists").isNumber() ? stats.path("goals").path("assists").asInt() : null,
                    stats.path("penalty").path("scored").isNumber() ? stats.path("penalty").path("scored").asInt() : null));
        }
        return new ListaGoleadores(nombreLiga(competicion), String.valueOf(anio), lista);
    }

    private String nombreLiga(String competicion) {
        String buscado = competicion.trim().toUpperCase();
        return LIGAS.stream()
                .filter(l -> l.codigo().equals(buscado))
                .map(Liga::nombre)
                .findFirst()
                .orElse(competicion);
    }

    @Override
    @Cacheable("partidos")
    public List<Partido> partidosDeEquipo(int equipoId, boolean proximos, int limite) {
        // El plan free no permite next/last: se pide la temporada completa (1 request, cacheado) y se recorta aquí
        List<Partido> temporada = parsearFixtures(get("/fixtures?team=%d&season=%d".formatted(equipoId, season)));
        Comparator<Partido> porFecha = Comparator.comparing(Partido::fechaUtc);
        return temporada.stream()
                .filter(p -> proximos ? !"FINISHED".equals(p.estado()) : "FINISHED".equals(p.estado()))
                .sorted(proximos ? porFecha : porFecha.reversed())
                .limit(limite)
                .toList();
    }

    // Localiza el fixture de un equipo en una jornada concreta (reutilizado por goles/alineaciones/estadísticas)
    private Partido localizarFixture(String competicion, int jornada, String equipo, Integer temporada) {
        return partidosPorJornada(competicion, jornada, temporada).stream()
                .filter(p -> coincideEquipo(equipo, p.local()) || coincideEquipo(equipo, p.visitante()))
                .findFirst()
                .orElseThrow(() -> new FutbolApiException(
                        "No encontré un partido de '%s' en la jornada %d de %s".formatted(equipo, jornada, competicion)));
    }

    // Resuelve el id de equipo de API-Football a partir de un nombre o apodo.
    // Ante varios resultados (p. ej. "America" → America Mineiro / Club America), prefiere la coincidencia exacta.
    private int idEquipo(String nombre) {
        JsonNode json = get("/teams?search={q}", nombre);
        JsonNode equipos = json.path("response");
        if (equipos.isEmpty()) {
            throw new FutbolApiException("No encontré ningún equipo llamado '%s'".formatted(nombre));
        }
        String buscado = FootballDataProvider.normalizar(nombre);
        JsonNode exacto = null;
        for (JsonNode e : equipos) {
            if (FootballDataProvider.normalizar(e.path("team").path("name").asText()).equals(buscado)) {
                exacto = e;
                break;
            }
        }
        return (exacto != null ? exacto : equipos.path(0)).path("team").path("id").asInt();
    }

    // Detalle de goleadores de un partido: localiza el fixture por equipo+jornada y lee sus eventos de gol
    @Override
    @Cacheable("partidos")
    public GolesPartido golesDePartido(String competicion, int jornada, String equipo, Integer temporada) {
        Partido partido = localizarFixture(competicion, jornada, equipo, temporada);
        JsonNode json = get("/fixtures/events?fixture=%d&type=Goal".formatted(partido.id()));
        List<GolPartido> goles = new ArrayList<>();
        for (JsonNode e : json.path("response")) {
            String detalle = e.path("detail").asText("");
            goles.add(new GolPartido(
                    e.path("team").path("name").asText(),
                    e.path("player").path("name").asText(),
                    e.path("time").path("elapsed").isNumber() ? e.path("time").path("elapsed").asInt() : null,
                    switch (detalle) {
                        case "Penalty" -> "penal";
                        case "Own Goal" -> "autogol";
                        default -> "gol";
                    }));
        }
        return new GolesPartido(partido.local(), partido.visitante(),
                partido.golesLocal(), partido.golesVisitante(), goles);
    }

    @Override
    @Cacheable("partidos")
    public AlineacionesPartido alineaciones(String competicion, int jornada, String equipo, Integer temporada) {
        Partido partido = localizarFixture(competicion, jornada, equipo, temporada);
        JsonNode json = get("/fixtures/lineups?fixture=%d".formatted(partido.id()));
        List<Alineacion> lista = new ArrayList<>();
        for (JsonNode a : json.path("response")) {
            List<String> titulares = new ArrayList<>();
            for (JsonNode j : a.path("startXI")) {
                titulares.add(j.path("player").path("name").asText());
            }
            List<String> suplentes = new ArrayList<>();
            for (JsonNode j : a.path("substitutes")) {
                suplentes.add(j.path("player").path("name").asText());
            }
            lista.add(new Alineacion(a.path("team").path("name").asText(),
                    a.path("formation").asText(""), titulares, suplentes));
        }
        if (lista.isEmpty()) {
            throw new FutbolApiException("No hay alineaciones registradas para ese partido");
        }
        return new AlineacionesPartido(partido.local(), partido.visitante(), lista);
    }

    @Override
    @Cacheable("partidos")
    public EstadisticasPartido estadisticasPartido(String competicion, int jornada, String equipo, Integer temporada) {
        Partido partido = localizarFixture(competicion, jornada, equipo, temporada);
        JsonNode json = get("/fixtures/statistics?fixture=%d".formatted(partido.id()));
        JsonNode equipos = json.path("response");
        if (equipos.size() < 2) {
            throw new FutbolApiException("No hay estadísticas registradas para ese partido");
        }
        // Se emparejan las estadísticas del primer equipo (local) con las del segundo (visitante) por nombre
        JsonNode statsLocal = equipos.path(0).path("statistics");
        JsonNode statsVisita = equipos.path(1).path("statistics");
        List<EstadisticaPartido> estadisticas = new ArrayList<>();
        for (int i = 0; i < statsLocal.size(); i++) {
            estadisticas.add(new EstadisticaPartido(
                    statsLocal.path(i).path("type").asText(),
                    statsLocal.path(i).path("value").asText("-"),
                    statsVisita.path(i).path("value").asText("-")));
        }
        return new EstadisticasPartido(partido.local(), partido.visitante(), estadisticas);
    }

    @Override
    public List<Partido> historial(String equipoA, String equipoB) {
        int idA = idEquipo(equipoA);
        int idB = idEquipo(equipoB);
        // El plan free no acepta el parámetro "last": se pide todo el h2h y se recortan los 10 más recientes en código
        List<Partido> todos = parsearFixtures(get("/fixtures/headtohead?h2h=%d-%d".formatted(idA, idB)));
        return todos.stream()
                .filter(p -> "FINISHED".equals(p.estado()))
                .sorted(Comparator.comparing(Partido::fechaUtc).reversed())
                .limit(10)
                .toList();
    }

    @Override
    @Cacheable("tablas")
    public Plantilla plantilla(String equipo) {
        int id = idEquipo(equipo);
        JsonNode json = get("/players/squads?team=%d".formatted(id));
        JsonNode nodo = json.path("response").path(0);
        List<JugadorPlantilla> jugadores = new ArrayList<>();
        for (JsonNode j : nodo.path("players")) {
            jugadores.add(new JugadorPlantilla(
                    j.path("name").asText(),
                    j.path("position").asText(""),
                    j.path("number").isNumber() ? j.path("number").asInt() : null,
                    j.path("age").isNumber() ? j.path("age").asInt() : null));
        }
        return new Plantilla(nodo.path("team").path("name").asText(equipo), jugadores);
    }

    @Override
    @Cacheable("goleadores")
    public EstadisticasJugador estadisticasJugador(String jugador, String competicion, Integer temporada) {
        int anio = temporada != null ? temporada : season;
        JsonNode json = get("/players?search={q}&league=%d&season=%d".formatted(ligaId(competicion), anio), jugador);
        JsonNode nodo = json.path("response").path(0);
        if (nodo.path("player").isMissingNode()) {
            throw new FutbolApiException(
                    "No encontré estadísticas de '%s' en %s temporada %d".formatted(jugador, competicion, anio));
        }
        JsonNode st = nodo.path("statistics").path(0);
        JsonNode juegos = st.path("games");
        JsonNode goles = st.path("goals");
        JsonNode tarjetas = st.path("cards");
        return new EstadisticasJugador(
                nodo.path("player").path("name").asText(),
                st.path("team").path("name").asText(""),
                nombreLiga(competicion),
                String.valueOf(anio),
                juegos.path("appearences").isNumber() ? juegos.path("appearences").asInt() : null,
                juegos.path("minutes").isNumber() ? juegos.path("minutes").asInt() : null,
                goles.path("total").isNumber() ? goles.path("total").asInt() : 0,
                goles.path("assists").isNumber() ? goles.path("assists").asInt() : 0,
                tarjetas.path("yellow").isNumber() ? tarjetas.path("yellow").asInt() : 0,
                tarjetas.path("red").isNumber() ? tarjetas.path("red").asInt() : 0,
                redondearValoracion(juegos.path("rating").asText("")));
    }

    // La API entrega la valoración con muchos decimales ("7.284848"); se deja a 1 decimal
    private String redondearValoracion(String rating) {
        if (rating.isBlank()) {
            return "";
        }
        try {
            return String.format(java.util.Locale.US, "%.1f", Double.parseDouble(rating));
        } catch (NumberFormatException e) {
            return rating;
        }
    }

    @Override
    @Cacheable("tablas")
    public List<Fichaje> fichajes(String equipo) {
        int id = idEquipo(equipo);
        JsonNode json = get("/transfers?team=%d".formatted(id));
        List<Fichaje> lista = new ArrayList<>();
        for (JsonNode registro : json.path("response")) {
            String jugador = registro.path("player").path("name").asText();
            if (jugador.isBlank() || "Data not available".equalsIgnoreCase(jugador)) {
                continue; // registros incompletos de la API
            }
            for (JsonNode t : registro.path("transfers")) {
                lista.add(new Fichaje(
                        jugador,
                        t.path("date").asText(""),
                        t.path("type").asText(""),
                        t.path("teams").path("out").path("name").asText(""),
                        t.path("teams").path("in").path("name").asText("")));
            }
        }
        // Más recientes primero, y se limita para no devolver el histórico completo
        return lista.stream()
                .sorted(Comparator.comparing(Fichaje::fecha, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(15)
                .toList();
    }

    @Override
    public List<Equipo> buscarEquipo(String texto) {
        JsonNode json = get("/teams?search={q}", texto);
        List<Equipo> lista = new ArrayList<>();
        for (JsonNode e : json.path("response")) {
            JsonNode equipo = e.path("team");
            lista.add(new Equipo(
                    equipo.path("id").asInt(),
                    equipo.path("name").asText(),
                    equipo.path("name").asText(),
                    equipo.path("code").asText(""),
                    equipo.path("logo").asText("")));
        }
        return lista;
    }

    // Casa apodos ("Barça"→"Barcelona", "Atleti"→"Atletico Madrid") sin confundir equipos que comparten
    // palabras de relleno ("Real Sociedad" vs "Real Madrid"): exige prefijo común ≥4 en tokens distintivos
    private boolean coincideEquipo(String buscado, String nombreEquipo) {
        String b = FootballDataProvider.normalizar(buscado);
        String n = FootballDataProvider.normalizar(nombreEquipo);
        if (n.contains(b) || b.contains(n)) {
            return true;
        }
        for (String tb : b.split("\\s+")) {
            if (tb.length() < 4 || RELLENO.contains(tb)) {
                continue;
            }
            for (String tn : n.split("\\s+")) {
                if (tn.length() < 4 || RELLENO.contains(tn)) {
                    continue;
                }
                if (prefijoComun(tb, tn) >= 4) {
                    return true;
                }
            }
        }
        return false;
    }

    private int prefijoComun(String a, String b) {
        int i = 0;
        while (i < a.length() && i < b.length() && a.charAt(i) == b.charAt(i)) {
            i++;
        }
        return i;
    }

    private int ligaId(String competicion) {
        String buscado = competicion.trim().toUpperCase();
        return LIGAS.stream()
                .filter(l -> l.codigo().equals(buscado))
                .map(Liga::id)
                .findFirst()
                .orElseGet(() -> {
                    try {
                        return Integer.parseInt(buscado);
                    } catch (NumberFormatException e) {
                        throw new FutbolApiException(
                                "Competición desconocida: " + competicion + ". Consulta las disponibles con listar_competiciones");
                    }
                });
    }

    private List<Partido> parsearFixtures(JsonNode json) {
        List<Partido> lista = new ArrayList<>();
        for (JsonNode f : json.path("response")) {
            JsonNode fixture = f.path("fixture");
            JsonNode goles = f.path("goals");
            lista.add(new Partido(
                    fixture.path("id").asLong(),
                    OffsetDateTime.parse(fixture.path("date").asText()).toInstant(),
                    f.path("league").path("name").asText(""),
                    jornada(f.path("league").path("round").asText("")),
                    f.path("teams").path("home").path("name").asText(),
                    f.path("teams").path("away").path("name").asText(),
                    goles.path("home").isNumber() ? goles.path("home").asInt() : null,
                    goles.path("away").isNumber() ? goles.path("away").asInt() : null,
                    mapearEstado(fixture.path("status").path("short").asText())));
        }
        return lista;
    }

    // Round llega como texto ("Apertura - 5"); extrae el número de jornada si existe
    private Integer jornada(String round) {
        Matcher m = NUMERO_FINAL.matcher(round);
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }

    private String mapearEstado(String corto) {
        return switch (corto) {
            case "NS", "TBD" -> "TIMED";
            case "1H", "HT", "2H", "ET", "BT", "P", "LIVE", "INT", "SUSP" -> "IN_PLAY";
            case "FT", "AET", "PEN", "AWD", "WO" -> "FINISHED";
            case "PST" -> "POSTPONED";
            case "CANC", "ABD" -> "CANCELLED";
            default -> corto;
        };
    }

    // API-Football devuelve HTTP 200 con el campo "errors" poblado cuando algo falla
    private JsonNode get(String ruta, Object... variables) {
        try {
            JsonNode json = http.get().uri(ruta, variables).retrieve().body(JsonNode.class);
            JsonNode errores = json.path("errors");
            if (errores.size() > 0) {
                List<String> mensajes = new ArrayList<>();
                if (errores.isObject()) {
                    errores.properties().forEach(e -> mensajes.add(e.getValue().asText()));
                } else {
                    for (JsonNode e : errores) {
                        mensajes.add(e.asText());
                    }
                }
                throw new FutbolApiException("API-Football: " + String.join(" ", mensajes));
            }
            return json;
        } catch (FutbolApiException e) {
            throw e;
        } catch (RestClientResponseException e) {
            throw new FutbolApiException("API-Football respondió %d en %s".formatted(e.getStatusCode().value(), ruta), e);
        } catch (Exception e) {
            throw new FutbolApiException("No se pudo consultar API-Football: " + e.getMessage(), e);
        }
    }
}
