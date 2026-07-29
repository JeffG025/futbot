package com.futbot.futbol.modelo;

import java.util.List;

// Estadísticas completas de un partido (posesión, tiros, córners...) entre local y visitante
public record EstadisticasPartido(String local, String visitante, List<EstadisticaPartido> estadisticas) {
}
