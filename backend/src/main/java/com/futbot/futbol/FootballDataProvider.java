package com.futbot.futbol;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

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

// Contrato de dominio: cualquier proveedor (mock, football-data.org, API-Football) lo implementa
public interface FootballDataProvider {

    String nombre();

    List<Competicion> competiciones();

    // competicion null = todas las disponibles
    List<Partido> partidosPorFecha(LocalDate fecha, String competicion);

    // Partidos de una jornada concreta con su marcador
    List<Partido> partidosPorJornada(String competicion, int jornada, Integer temporada);

    // temporada null = la vigente; jornada null = la tabla final/actual, un número = la tabla hasta esa jornada.
    // El resultado siempre indica a qué temporada corresponde.
    Tabla tabla(String competicion, Integer temporada, Integer jornada);

    // Atajo para la tabla completa (jornada null)
    default Tabla tabla(String competicion, Integer temporada) {
        return tabla(competicion, temporada, null);
    }

    ListaGoleadores goleadores(String competicion, Integer temporada);

    // Ranking de asistencias: no todos los proveedores lo publican
    default ListaGoleadores asistencias(String competicion, Integer temporada) {
        throw new FutbolApiException(
                "El proveedor de datos actual no publica un ranking de máximos asistentes; solo las asistencias de los máximos goleadores");
    }

    // Goleadores de un partido concreto (equipo dentro de una jornada): no todos los proveedores lo publican
    default GolesPartido golesDePartido(String competicion, int jornada, String equipo, Integer temporada) {
        throw new FutbolApiException(
                "El proveedor de datos de esta liga no ofrece el detalle de quién anotó en cada partido");
    }

    // Los siguientes datos "extra" solo los publica API-Football (temporadas 2022-2024):

    // Historial de enfrentamientos entre dos equipos
    default List<Partido> historial(String equipoA, String equipoB) {
        throw new FutbolApiException("El detalle de enfrentamientos directos solo está disponible para las ligas de API-Football");
    }

    // Plantilla actual de un equipo
    default Plantilla plantilla(String equipo) {
        throw new FutbolApiException("La plantilla detallada solo está disponible para las ligas de API-Football");
    }

    // Alineaciones (once y formación) de un partido
    default AlineacionesPartido alineaciones(String competicion, int jornada, String equipo, Integer temporada) {
        throw new FutbolApiException("Las alineaciones solo están disponibles para las ligas de API-Football (temporadas 2022-2024)");
    }

    // Estadísticas de un partido (posesión, tiros, córners...)
    default EstadisticasPartido estadisticasPartido(String competicion, int jornada, String equipo, Integer temporada) {
        throw new FutbolApiException("Las estadísticas de partido solo están disponibles para las ligas de API-Football (temporadas 2022-2024)");
    }

    // Fichajes (altas y bajas) de un equipo
    default List<Fichaje> fichajes(String equipo) {
        throw new FutbolApiException("Los fichajes solo están disponibles para las ligas de API-Football");
    }

    // Estadísticas de un jugador en una competición y temporada (goles, minutos, tarjetas...)
    default EstadisticasJugador estadisticasJugador(String jugador, String competicion, Integer temporada) {
        throw new FutbolApiException("Las estadísticas de jugador solo están disponibles para las ligas de API-Football (temporadas 2022-2024)");
    }

    List<Partido> partidosDeEquipo(int equipoId, boolean proximos, int limite);

    List<Equipo> buscarEquipo(String texto);

    // Minúsculas y sin acentos para comparar nombres de equipos
    static String normalizar(String texto) {
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinAcentos.toLowerCase(Locale.ROOT).trim();
    }
}
