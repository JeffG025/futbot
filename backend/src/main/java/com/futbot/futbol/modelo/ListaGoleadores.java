package com.futbot.futbol.modelo;

import java.util.List;

// Goleadores etiquetados con la temporada a la que pertenecen
public record ListaGoleadores(String competicion, String temporada, List<Goleador> goleadores) {
}
