package com.futbot.futbol.modelo;

// Fila de la tabla de posiciones; "grupo" solo viene cuando la competición tiene varias tablas (grupos, conferencias)
public record PosicionTabla(
        String grupo,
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
