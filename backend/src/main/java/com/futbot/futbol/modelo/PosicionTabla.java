package com.futbot.futbol.modelo;

// Fila de la tabla de posiciones de una liga
public record PosicionTabla(
        int posicion,
        String equipo,
        int jugados,
        int ganados,
        int empatados,
        int perdidos,
        int golesFavor,
        int golesContra,
        int diferencia,
        int puntos) {
}
