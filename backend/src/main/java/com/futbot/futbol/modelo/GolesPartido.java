package com.futbot.futbol.modelo;

import java.util.List;

// Marcador de un partido con el detalle de sus goleadores
public record GolesPartido(
        String local,
        String visitante,
        Integer golesLocal,
        Integer golesVisitante,
        List<GolPartido> goles) {
}
