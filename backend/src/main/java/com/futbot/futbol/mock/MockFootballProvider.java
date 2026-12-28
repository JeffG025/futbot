package com.futbot.futbol.mock;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.futbot.futbol.FootballDataProvider;
import com.futbot.futbol.FutbolApiException;
import com.futbot.futbol.modelo.Competicion;
import com.futbot.futbol.modelo.Equipo;
import com.futbot.futbol.modelo.Goleador;
import com.futbot.futbol.modelo.ListaGoleadores;
import com.futbot.futbol.modelo.Partido;
import com.futbot.futbol.modelo.PosicionTabla;
import com.futbot.futbol.modelo.Tabla;

// Datos ficticios para desarrollar sin API key (futbol.provider=mock o ausente)
@Component
@ConditionalOnProperty(name = "futbol.provider", havingValue = "mock", matchIfMissing = true)
public class MockFootballProvider implements FootballDataProvider {

    private static final String LIGA = "PD";

    // Ids reales de football-data.org para que la transición al proveedor real sea directa
    private static final List<Equipo> EQUIPOS = List.of(
            new Equipo(86, "Real Madrid CF", "Real Madrid", "RMA", ""),
            new Equipo(81, "FC Barcelona", "Barcelona", "BAR", ""),
            new Equipo(78, "Atlético de Madrid", "Atlético", "ATM", ""),
            new Equipo(77, "Athletic Club", "Athletic", "ATH", ""),
            new Equipo(90, "Real Betis", "Betis", "BET", ""),
            new Equipo(94, "Villarreal CF", "Villarreal", "VIL", ""),
            new Equipo(95, "Valencia CF", "Valencia", "VAL", ""),
            new Equipo(559, "Sevilla FC", "Sevilla", "SEV", ""),
            new Equipo(57, "Arsenal FC", "Arsenal", "ARS", ""),
            new Equipo(64, "Liverpool FC", "Liverpool", "LIV", ""),
            new Equipo(65, "Manchester City FC", "Man City", "MCI", ""),
            new Equipo(66, "Manchester United FC", "Man United", "MUN", ""));

    @Override
    public String nombre() {
        return "mock (datos de prueba)";
    }

    @Override
    public List<Competicion> competiciones() {
        return List.of(new Competicion(LIGA, "La Liga", "España", ""));
    }

    // Sin esto, preguntar por la Premier devolvería equipos españoles
    private static void exigirLiga(String competicion) {
        if (competicion != null && !competicion.isBlank() && !LIGA.equalsIgnoreCase(competicion.trim())) {
            throw new FutbolApiException("Los datos de prueba solo incluyen La Liga (PD)");
        }
    }

    @Override
    public List<Partido> partidosPorFecha(LocalDate fecha, String competicion) {
        exigirLiga(competicion);
        return List.of(
                new Partido(1001, fecha.atTime(14, 0).toInstant(ZoneOffset.UTC), "La Liga", 20,
                        "Real Madrid", "FC Barcelona", 2, 1, "FINISHED"),
                new Partido(1002, fecha.atTime(16, 15).toInstant(ZoneOffset.UTC), "La Liga", 20,
                        "Sevilla FC", "Valencia CF", 1, 0, "IN_PLAY"),
                new Partido(1003, fecha.atTime(19, 30).toInstant(ZoneOffset.UTC), "La Liga", 20,
                        "Athletic Club", "Atlético de Madrid", null, null, "TIMED"));
    }

    @Override
    public List<Partido> partidosPorJornada(String competicion, int jornada, Integer temporada) {
        return partidosPorFecha(LocalDate.now(), competicion).stream()
                .map(p -> new Partido(p.id(), p.fechaUtc(), p.competicion(), jornada,
                        p.local(), p.visitante(), p.golesLocal(), p.golesVisitante(), p.estado()))
                .toList();
    }

    @Override
    public Tabla tabla(String competicion, Integer temporada, Integer jornada) {
        exigirLiga(competicion);
        return new Tabla(competicion, temporada != null ? String.valueOf(temporada) : "2025-26", jornada, List.of(
                new PosicionTabla(null, 1, "Real Madrid", 19, 14, 3, 2, 42, 15, 27, 45),
                new PosicionTabla(null, 2, "Barcelona", 19, 13, 4, 2, 48, 20, 28, 43),
                new PosicionTabla(null, 3, "Atlético de Madrid", 19, 11, 5, 3, 30, 14, 16, 38),
                new PosicionTabla(null, 4, "Athletic Club", 19, 9, 6, 4, 27, 18, 9, 33),
                new PosicionTabla(null, 5, "Real Betis", 19, 8, 6, 5, 25, 22, 3, 30),
                new PosicionTabla(null, 6, "Villarreal", 19, 8, 4, 7, 29, 26, 3, 28),
                new PosicionTabla(null, 7, "Valencia", 19, 6, 6, 7, 20, 23, -3, 24),
                new PosicionTabla(null, 8, "Sevilla", 19, 5, 7, 7, 19, 24, -5, 22)));
    }

    @Override
    public ListaGoleadores goleadores(String competicion, Integer temporada) {
        exigirLiga(competicion);
        return new ListaGoleadores(competicion, temporada != null ? String.valueOf(temporada) : "2025-26", List.of(
                new Goleador("Kylian Mbappé", "Real Madrid", 17, 4, 3),
                new Goleador("Robert Lewandowski", "Barcelona", 15, 2, 2),
                new Goleador("Alexander Sørloth", "Atlético de Madrid", 11, 1, 0),
                new Goleador("Nico Williams", "Athletic Club", 9, 6, 1),
                new Goleador("Ayoze Pérez", "Villarreal", 8, 3, 0)));
    }

    @Override
    public List<Partido> partidosDeEquipo(int equipoId, boolean proximos, int limite) {
        String equipo = EQUIPOS.stream()
                .filter(e -> e.id() == equipoId)
                .map(Equipo::nombre)
                .findFirst()
                .orElse("Equipo " + equipoId);
        List<String> rivales = List.of("Real Betis", "Villarreal CF", "Valencia CF", "Sevilla FC", "Athletic Club");
        LocalDate hoy = LocalDate.now();
        return IntStream.range(0, Math.min(limite, rivales.size()))
                .mapToObj(i -> {
                    LocalDate fecha = proximos ? hoy.plusDays(7L * (i + 1)) : hoy.minusDays(7L * (i + 1));
                    Integer golesLocal = proximos ? null : 2;
                    Integer golesVisitante = proximos ? null : i % 2;
                    return new Partido(2000 + i, fecha.atTime(19, 0).toInstant(ZoneOffset.UTC), "La Liga",
                            proximos ? 21 + i : 19 - i, equipo, rivales.get(i),
                            golesLocal, golesVisitante, proximos ? "TIMED" : "FINISHED");
                })
                .toList();
    }

    @Override
    public List<Equipo> buscarEquipo(String texto) {
        String buscado = FootballDataProvider.normalizar(texto);
        return EQUIPOS.stream()
                .filter(e -> FootballDataProvider.normalizar(e.nombre()).contains(buscado)
                        || FootballDataProvider.normalizar(e.nombreCorto()).contains(buscado)
                        || FootballDataProvider.normalizar(e.siglas()).equals(buscado))
                .toList();
    }
}
