package com.futbot.futbol.modelo;

// Un gol dentro de un partido: quién lo anotó, en qué minuto y de qué tipo (normal, penal, autogol)
public record GolPartido(String equipo, String jugador, Integer minuto, String tipo) {
}
