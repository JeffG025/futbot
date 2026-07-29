package com.futbot.futbol.modelo;

import java.util.List;

// Tabla de posiciones etiquetada con su temporada y, si es parcial, la jornada hasta la que llega
public record Tabla(String competicion, String temporada, Integer hastaJornada, List<PosicionTabla> posiciones) {
}
