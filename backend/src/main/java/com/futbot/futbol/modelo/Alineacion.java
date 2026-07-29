package com.futbot.futbol.modelo;

import java.util.List;

// Alineación de un equipo en un partido: formación y once titular
public record Alineacion(String equipo, String formacion, List<String> titulares, List<String> suplentes) {
}
