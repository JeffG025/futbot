package com.futbot.futbol.modelo;

// Estadísticas de un jugador en una competición y temporada
public record EstadisticasJugador(
        String nombre,
        String equipo,
        String competicion,
        String temporada,
        Integer partidos,
        Integer minutos,
        Integer goles,
        Integer asistencias,
        Integer amarillas,
        Integer rojas,
        String valoracion) {
}
