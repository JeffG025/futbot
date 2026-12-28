package com.futbot.futbol.modelo;

// Un gol dentro de un partido: quién lo anotó, en qué minuto ("45+2") y de qué tipo (gol, penal, autogol)
public record GolPartido(String equipo, String jugador, String minuto, String tipo) {
}
