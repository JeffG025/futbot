package com.futbot.futbol.apifootball;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.futbot.config.ClienteHttp;
import com.futbot.futbol.FootballDataProvider;
import com.futbot.futbol.FutbolApiException;
import com.futbot.futbol.NombresEquipo;
import com.futbot.futbol.modelo.Alineacion;
import com.futbot.futbol.modelo.AlineacionesPartido;
import com.futbot.futbol.modelo.Competicion;
import com.futbot.futbol.modelo.Equipo;
import com.futbot.futbol.modelo.EstadisticaPartido;
import com.futbot.futbol.modelo.EstadisticasJugador;
import com.futbot.futbol.modelo.EstadisticasPartido;
import com.futbot.futbol.modelo.Fichaje;
import com.futbot.futbol.modelo.GolPartido;
import com.futbot.futbol.modelo.Goleador;
import com.futbot.futbol.modelo.GolesPartido;
import com.futbot.futbol.modelo.JugadorPlantilla;
import com.futbot.futbol.modelo.ListaGoleadores;
import com.futbot.futbol.modelo.Partido;
import com.futbot.futbol.modelo.Plantilla;
import com.futbot.futbol.modelo.PosicionTabla;
import com.futbot.futbol.modelo.Tabla;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import tools.jackson.databind.JsonNode;

// Proveedor API-Football v3 (api-sports.io): 1000+ ligas incl. Liga MX.
// Plan free: 100 req/día y solo temporadas 2022-2024 (futbol.apifootball.season)
@Component
@ConditionalOnExpression("'${futbol.provider:mock}' == 'apifootball' or '${futbol.provider:mock}' == 'combinado'")
public class ApiFootballClient implements FootballDataProvider {

    private static final Logger log = LoggerFactory.getLogger(ApiFootballClient.class);

    private static final int LIGA_MX = 262;
    private static final int MAX_EQUIPOS = 8;

    // Ligas que se juegan de enero a diciembre: su temporada es el año de la fecha
    private static final Set<Integer> LIGAS_DE_ANIO = Set.of(71, 253);

    private record Liga(String codigo, int id, String nombre, String pais) {
    }

    private static final List<Liga> LIGAS = List.of(
            new Liga("MXA", LIGA_MX, "Liga MX Apertura", "México"),
            new Liga("MXC", LIGA_MX, "Liga MX Clausura", "México"),
            new Liga("MX", LIGA_MX, "Liga MX", "México"),
            new Liga("PL", 39, "Premier League", "Inglaterra"),
            new Liga("PD", 140, "La Liga", "España"),
            new Liga("SA", 135, "Serie A", "Italia"),
            new Liga("BL1", 78, "Bundesliga", "Alemania"),
            new Liga("FL1", 61, "Ligue 1", "Francia"),
            new Liga("CL", 2, "UEFA Champions League", "Europa"),
            new Liga("BSA", 71, "Brasileirão Serie A", "Brasil"),
            new Liga("MLS", 253, "MLS", "Estados Unidos"));

    // "Apertura - 5", "Group A - 2" o "Regular Season - 10"; "Round of 16" no es una jornada
    private static final Pattern NUMERO_JORNADA = Pattern.compile(" - (\\d+)$");

    // Cada respuesta se guarda por su ruta: el plan gratuito da 100 peticiones al día y casi todo son temporadas cerradas
    private final Cache<String, JsonNode> respuestas = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofHours(12))
            .maximumSize(60)
            .build();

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
        this.http = ClienteHttp.conEspera(Duration.ofSeconds(20))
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
    public List<Partido> partidosPorFecha(LocalDate fecha, String competicion) {
        String ruta = competicion == null || competicion.isBlank()
                ? "/fixtures?date=%s".formatted(fecha)
                : "/fixtures?date=%s&league=%d&season=%d".formatted(
                        fecha, ligaId(competicion), temporadaDe(fecha, ligaId(competicion)));
        return delTorneo(competicion, parsearFixtures(get(ruta)));
    }

    // Las ligas europeas y la Liga MX empiezan en julio: marzo de 2024 es de la temporada 2023
    private static int temporadaDe(LocalDate fecha, int liga) {
        return LIGAS_DE_ANIO.contains(liga) || fecha.getMonthValue() >= 7 ? fecha.getYear() : fecha.getYear() - 1;
    }

    // Con MXA o MXC deja solo los partidos de ese torneo: Apertura y Clausura repiten los números de jornada
    private List<Partido> delTorneo(String competicion, List<Partido> partidos) {
        String torneo = torneo(competicion);
        return torneo == null ? partidos : partidos.stream().filter(p -> p.competicion().endsWith(torneo)).toList();
    }

    private static String torneo(String competicion) {
        return switch (competicion == null ? "" : competicion.trim().toUpperCase()) {
            case "MXA" -> "Apertura";
            case "MXC" -> "Clausura";
            default -> null;
        };
    }

    // El free tier de API-Football no expone la temporada completa por jornada de forma barata:
    // se traen todos los partidos de la temporada (1 request cacheado) y se filtran por número de ronda
    @Override
    public List<Partido> partidosPorJornada(String competicion, int jornada, Integer temporada) {
        int anio = temporada != null ? temporada : season;
        List<Partido> temporadaCompleta = parsearFixtures(
                get("/fixtures?league=%d&season=%d".formatted(ligaId(competicion), anio)));
        return delTorneo(competicion, temporadaCompleta).stream()
                .filter(p -> p.jornada() != null && p.jornada() == jornada)
                .toList();
    }

    @Override
    public Tabla tabla(String competicion, Integer temporada, Integer jornada) {
        if (jornada != null) {
            throw new FutbolApiException(
                    "El proveedor de datos de esta liga solo entrega la tabla final de la temporada, no la tabla parcial hasta una jornada concreta");
        }
        int anio = temporada != null ? temporada : season;
        JsonNode json = get("/standings?league=%d&season=%d".formatted(ligaId(competicion), anio));
        List<PosicionTabla> filas = new ArrayList<>();
        JsonNode grupos = json.path("response").path(0).path("league").path("standings");
        String torneo = torneo(competicion);
        for (JsonNode grupo : grupos) {
            for (JsonNode fila : grupo) {
                String nombreGrupo = fila.path("group").asString("");
                if (torneo != null && !nombreGrupo.contains(torneo)) {
                    continue;
                }
                JsonNode todo = fila.path("all");
                filas.add(new PosicionTabla(
                        grupos.size() > 1 ? nombreGrupo : null,
                        fila.path("rank").asInt(),
                        fila.path("team").path("name").asString(""),
                        todo.path("played").asInt(),
                        todo.path("win").asInt(),
                        todo.path("draw").asInt(),
                        todo.path("lose").asInt(),
                        todo.path("goals").path("for").asInt(),
                        todo.path("goals").path("against").asInt(),
                        fila.path("goalsDiff").asInt(),
                        fila.path("points").asInt()));
            }
        }
        return new Tabla(nombreLiga(competicion), String.valueOf(anio), null, filas);
    }

    @Override
    public ListaGoleadores asistencias(String competicion, Integer temporada) {
        return ranking("/players/topassists", competicion, temporada);
    }

    @Override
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
        List<Partido> partidos = NombresEquipo.mejores(equipo,
                partidosPorJornada(competicion, jornada, temporada),
                p -> Math.max(NombresEquipo.parecido(equipo, p.local()), NombresEquipo.parecido(equipo, p.visitante())));
        if (partidos.isEmpty()) {
            throw new FutbolApiException(
                    "No encontré un partido de '%s' en la jornada %d de %s".formatted(equipo, jornada, nombreLiga(competicion)));
        }
        if (partidos.size() > 1) {
            throw new FutbolApiException("Hay más de un partido posible: %s. Pide el torneo (MXA o MXC) o el nombre completo del equipo"
                    .formatted(partidos.stream().map(p -> "%s vs %s, %s".formatted(p.local(), p.visitante(), p.competicion()))
                            .collect(Collectors.joining("; "))));
        }
        return partidos.getFirst();
    }

    // Resuelve el id a partir de un nombre o apodo
    private int idEquipo(String nombre) {
        List<Equipo> equipos = buscarEquipo(nombre);
        if (equipos.isEmpty()) {
            throw new FutbolApiException("No encontré ningún equipo llamado '%s'".formatted(nombre));
        }
        return equipos.getFirst().id();
    }

    // Detalle de goleadores de un partido: localiza el fixture por equipo+jornada y lee sus eventos de gol
    @Override
    public GolesPartido golesDePartido(String competicion, int jornada, String equipo, Integer temporada) {
        Partido partido = localizarFixture(competicion, jornada, equipo, temporada);
        JsonNode json = get("/fixtures/events?fixture=%d&type=Goal".formatted(partido.id()));
        List<GolPartido> goles = new ArrayList<>();
        for (JsonNode e : json.path("response")) {
            String detalle = e.path("detail").asText("");
            // La API mezcla aquí los penales fallados y los de la tanda, que no cuentan como goles
            if ("Missed Penalty".equals(detalle) || "Penalty Shootout".equals(e.path("comments").asString(""))) {
                continue;
            }
            goles.add(new GolPartido(
                    e.path("team").path("name").asText(),
                    e.path("player").path("name").asText(),
                    minuto(e.path("time")),
                    switch (detalle) {
                        case "Penalty" -> "penal";
                        case "Own Goal" -> "autogol";
                        default -> "gol";
                    }));
        }
        return new GolesPartido(partido.local(), partido.visitante(),
                partido.golesLocal(), partido.golesVisitante(), goles);
    }

    private static String minuto(JsonNode tiempo) {
        if (!tiempo.path("elapsed").isNumber()) {
            return null;
        }
        String minuto = String.valueOf(tiempo.path("elapsed").asInt());
        return tiempo.path("extra").isNumber() ? minuto + "+" + tiempo.path("extra").asInt() : minuto;
    }

    @Override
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
    public EstadisticasPartido estadisticasPartido(String competicion, int jornada, String equipo, Integer temporada) {
        Partido partido = localizarFixture(competicion, jornada, equipo, temporada);
        JsonNode json = get("/fixtures/statistics?fixture=%d".formatted(partido.id()));
        JsonNode equipos = json.path("response");
        if (equipos.size() < 2) {
            throw new FutbolApiException("No hay estadísticas registradas para ese partido");
        }
        // El orden de los equipos y de los datos no está garantizado: se emparejan por nombre
        int local = partido.local().equals(equipos.path(1).path("team").path("name").asString("")) ? 1 : 0;
        Map<String, String> delLocal = porTipo(equipos.path(local));
        Map<String, String> delVisitante = porTipo(equipos.path(1 - local));
        List<EstadisticaPartido> estadisticas = delLocal.entrySet().stream()
                .map(e -> new EstadisticaPartido(e.getKey(), e.getValue(), delVisitante.getOrDefault(e.getKey(), "-")))
                .toList();
        return new EstadisticasPartido(partido.local(), partido.visitante(), estadisticas);
    }

    private static Map<String, String> porTipo(JsonNode equipo) {
        Map<String, String> datos = new LinkedHashMap<>();
        for (JsonNode dato : equipo.path("statistics")) {
            JsonNode valor = dato.path("value");
            datos.put(dato.path("type").asString(""), valor.isNull() || valor.isMissingNode() ? "-" : valor.asString("-"));
        }
        return datos;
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
    public EstadisticasJugador estadisticasJugador(String jugador, String competicion, Integer temporada) {
        int anio = temporada != null ? temporada : season;
        JsonNode nodo = buscarJugador(jugador, ligaId(competicion), anio);
        if (nodo == null) {
            throw new FutbolApiException("No encontré estadísticas de '%s' en %s, temporada %d"
                    .formatted(jugador, nombreLiga(competicion), anio));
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

    // La API busca por una sola palabra: si el nombre completo no da nada, se prueba con el apellido
    private JsonNode buscarJugador(String jugador, int liga, int anio) {
        String nombre = busqueda(jugador);
        String apellido = nombre.substring(nombre.lastIndexOf(' ') + 1);
        for (String q : apellido.length() < 3 || apellido.equals(nombre) ? List.of(nombre) : List.of(nombre, apellido)) {
            JsonNode encontrado = null;
            double mejor = -1;
            for (JsonNode opcion : get("/players?search={q}&league=%d&season=%d".formatted(liga, anio), q).path("response")) {
                JsonNode datos = opcion.path("player");
                double parecido = NombresEquipo.parecido(nombre,
                        datos.path("firstname").asString("") + " " + datos.path("lastname").asString(""));
                if (parecido > mejor) {
                    mejor = parecido;
                    encontrado = opcion;
                }
            }
            if (encontrado != null) {
                return encontrado;
            }
        }
        return null;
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
        JsonNode json = get("/teams?search={q}", busqueda(texto));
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
        // La API ordena por id: "León" devolvía primero a la Cultural Leonesa
        return lista.stream()
                .sorted(Comparator.comparingDouble((Equipo e) -> NombresEquipo.parecido(texto, e.nombre())).reversed())
                .limit(MAX_EQUIPOS)
                .toList();
    }

    // La API solo acepta letras sin acento, números y espacios, con tres caracteres o más
    private static String busqueda(String texto) {
        String limpia = NombresEquipo.limpiar(texto);
        if (limpia.length() < 3) {
            throw new FutbolApiException("Escribe al menos tres letras del nombre para buscar");
        }
        return limpia;
    }

    private int ligaId(String competicion) {
        String buscado = competicion.trim().toUpperCase();
        return LIGAS.stream()
                .filter(l -> l.codigo().equals(buscado))
                .map(Liga::id)
                .findFirst()
                .orElseThrow(() -> new FutbolApiException(
                        "Competición desconocida: " + competicion + ". Consulta las disponibles con listar_competiciones"));
    }

    private List<Partido> parsearFixtures(JsonNode json) {
        List<Partido> lista = new ArrayList<>();
        for (JsonNode f : json.path("response")) {
            JsonNode fixture = f.path("fixture");
            JsonNode goles = f.path("goals");
            lista.add(new Partido(
                    fixture.path("id").asLong(),
                    OffsetDateTime.parse(fixture.path("date").asText()).toInstant(),
                    nombreCompeticion(f.path("league")),
                    jornada(f.path("league").path("round").asText("")),
                    f.path("teams").path("home").path("name").asText(),
                    f.path("teams").path("away").path("name").asText(),
                    goles.path("home").isNumber() ? goles.path("home").asInt() : null,
                    goles.path("away").isNumber() ? goles.path("away").asInt() : null,
                    mapearEstado(fixture.path("status").path("short").asText())));
        }
        return lista;
    }

    // Distingue los dos torneos de la Liga MX, que la API entrega juntos en la misma temporada
    private static String nombreCompeticion(JsonNode liga) {
        String nombre = liga.path("name").asString("");
        String ronda = liga.path("round").asString("");
        for (String torneo : List.of("Apertura", "Clausura")) {
            if (liga.path("id").asInt() == LIGA_MX && ronda.startsWith(torneo)) {
                return nombre + " " + torneo;
            }
        }
        return nombre;
    }

    // Round llega como texto ("Apertura - 5"); extrae el número de jornada si existe
    private Integer jornada(String round) {
        Matcher m = NUMERO_JORNADA.matcher(round);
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

    private JsonNode get(String ruta, Object... variables) {
        return respuestas.get(ruta + "|" + List.of(variables), clave -> pedir(ruta, variables));
    }

    // API-Football devuelve HTTP 200 con el campo "errors" poblado cuando algo falla
    private JsonNode pedir(String ruta, Object... variables) {
        try {
            JsonNode json = http.get().uri(ruta, variables).retrieve().body(JsonNode.class);
            JsonNode errores = json.path("errors");
            if (!errores.isEmpty()) {
                log.warn("API-Football rechazó {}: {}", ruta, errores);
                throw new FutbolApiException(mensaje(errores));
            }
            return json;
        } catch (RestClientException e) {
            log.warn("API-Football falló en {}: {}", ruta, e.getClass().getSimpleName());
            throw new FutbolApiException("El proveedor de datos no contestó. Inténtalo de nuevo en unos minutos", e);
        }
    }

    // La clave de cada error dice de qué se trata; el texto original habla de planes y rutas internas
    private static String mensaje(JsonNode errores) {
        if (errores.has("plan")) {
            return "Ese dato solo está disponible para las temporadas 2022 a 2024";
        }
        if (errores.has("rateLimit")) {
            return "Se alcanzó el límite de consultas por minuto del proveedor de datos; vuelve a intentarlo en un minuto";
        }
        if (errores.has("requests")) {
            return "Se alcanzó el límite de consultas de hoy del proveedor de datos; vuelve a intentarlo mañana";
        }
        return "El proveedor de datos no pudo responder esa consulta";
    }
}
