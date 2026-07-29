package com.futbot.futbol.modelo;

import java.util.List;

// Alineaciones de ambos equipos en un partido
public record AlineacionesPartido(String local, String visitante, List<Alineacion> alineaciones) {
}
