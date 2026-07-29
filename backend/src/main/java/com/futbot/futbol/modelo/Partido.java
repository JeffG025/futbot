package com.futbot.futbol.modelo;

import java.time.Instant;

// Partido con marcador (goles null si aún no se juega)
public record Partido(
        long id,
        Instant fechaUtc,
        String competicion,
        Integer jornada,
        String local,
        String visitante,
        Integer golesLocal,
        Integer golesVisitante,
        String estado) {
}
