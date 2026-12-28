package com.futbot.futbol.combinado;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import com.futbot.futbol.FootballDataProvider;
import com.futbot.futbol.apifootball.ApiFootballClient;
import com.futbot.futbol.footballdata.FootballDataOrgClient;
import com.futbot.futbol.modelo.AlineacionesPartido;
import com.futbot.futbol.modelo.Competicion;
import com.futbot.futbol.modelo.Equipo;
import com.futbot.futbol.modelo.EstadisticasJugador;
import com.futbot.futbol.modelo.EstadisticasPartido;
import com.futbot.futbol.modelo.Fichaje;
import com.futbot.futbol.modelo.GolesPartido;
import com.futbot.futbol.modelo.ListaGoleadores;
import com.futbot.futbol.modelo.Partido;
import com.futbot.futbol.modelo.Plantilla;
import com.futbot.futbol.modelo.Tabla;

// Enruta cada consulta al proveedor que mejor la cubre, sin que el bot tenga que saberlo:
// ligas que football-data.org no incluye (Liga MX, MLS) van a API-Football; el resto a football-data.org
@Component
@Primary
@ConditionalOnProperty(name = "futbol.provider", havingValue = "combinado")
public class ProveedorCombinado implements FootballDataProvider {

    private static final Set<String> COMPETICIONES_APIFOOTBALL = Set.of("MX", "MXA", "MXC", "MLS");

    // Los ids de equipo no son compatibles entre proveedores: se marcan los de API-Football con este desplazamiento
    private static final int OFFSET_APIFOOTBALL = 1_000_000;

    private final FootballDataOrgClient footballData;
    private final ApiFootballClient apiFootball;

    public ProveedorCombinado(FootballDataOrgClient footballData, ApiFootballClient apiFootball) {
        this.footballData = footballData;
        this.apiFootball = apiFootball;
    }

    @Override
    public String nombre() {
        return "football-data.org (temporada actual) + " + apiFootball.nombre() + " para Liga MX y MLS";
    }

    private FootballDataProvider para(String competicion) {
        return competicion != null && COMPETICIONES_APIFOOTBALL.contains(competicion.trim().toUpperCase())
                ? apiFootball
                : footballData;
    }

    @Override
    public List<Competicion> competiciones() {
        List<Competicion> todas = new ArrayList<>(footballData.competiciones());
        apiFootball.competiciones().stream()
                .filter(c -> COMPETICIONES_APIFOOTBALL.contains(c.codigo()))
                .forEach(todas::add);
        return todas;
    }

    @Override
    public List<Partido> partidosPorFecha(LocalDate fecha, String competicion) {
        // Sin competición concreta se usa football-data.org, que sí cubre la temporada en curso
        return para(competicion).partidosPorFecha(fecha, competicion);
    }

    @Override
    public List<Partido> partidosPorJornada(String competicion, int jornada, Integer temporada) {
        return para(competicion).partidosPorJornada(competicion, jornada, temporada);
    }

    @Override
    public Tabla tabla(String competicion, Integer temporada, Integer jornada) {
        return para(competicion).tabla(competicion, temporada, jornada);
    }

    @Override
    public ListaGoleadores goleadores(String competicion, Integer temporada) {
        return para(competicion).goleadores(competicion, temporada);
    }

    @Override
    public ListaGoleadores asistencias(String competicion, Integer temporada) {
        return para(competicion).asistencias(competicion, temporada);
    }

    // Solo API-Football publica estos datos "extra" (football-data.org gratis no los trae),
    // así que siempre salen de ahí, cubriendo las temporadas 2022-2024 de las ligas top y Liga MX
    @Override
    public GolesPartido golesDePartido(String competicion, int jornada, String equipo, Integer temporada) {
        return apiFootball.golesDePartido(competicion, jornada, equipo, temporada);
    }

    @Override
    public AlineacionesPartido alineaciones(String competicion, int jornada, String equipo, Integer temporada) {
        return apiFootball.alineaciones(competicion, jornada, equipo, temporada);
    }

    @Override
    public EstadisticasPartido estadisticasPartido(String competicion, int jornada, String equipo, Integer temporada) {
        return apiFootball.estadisticasPartido(competicion, jornada, equipo, temporada);
    }

    @Override
    public List<Partido> historial(String equipoA, String equipoB) {
        return apiFootball.historial(equipoA, equipoB);
    }

    @Override
    public Plantilla plantilla(String equipo) {
        return apiFootball.plantilla(equipo);
    }

    @Override
    public List<Fichaje> fichajes(String equipo) {
        return apiFootball.fichajes(equipo);
    }

    @Override
    public EstadisticasJugador estadisticasJugador(String jugador, String competicion, Integer temporada) {
        return apiFootball.estadisticasJugador(jugador, competicion, temporada);
    }

    @Override
    public List<Partido> partidosDeEquipo(int equipoId, boolean proximos, int limite) {
        return equipoId >= OFFSET_APIFOOTBALL
                ? apiFootball.partidosDeEquipo(equipoId - OFFSET_APIFOOTBALL, proximos, limite)
                : footballData.partidosDeEquipo(equipoId, proximos, limite);
    }

    // Se consulta primero el catálogo local de football-data.org; solo si no hay coincidencia
    // se gasta una petición de API-Football (cuota de 100/día)
    @Override
    public List<Equipo> buscarEquipo(String texto) {
        List<Equipo> encontrados = footballData.buscarEquipo(texto);
        if (!encontrados.isEmpty()) {
            return encontrados;
        }
        return apiFootball.buscarEquipo(texto).stream()
                .map(e -> new Equipo(e.id() + OFFSET_APIFOOTBALL, e.nombre(), e.nombreCorto(), e.siglas(), e.escudoUrl()))
                .toList();
    }
}
