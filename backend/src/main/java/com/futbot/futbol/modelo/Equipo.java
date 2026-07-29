package com.futbot.futbol.modelo;

// Equipo con el id del proveedor de datos y su escudo para la UI
public record Equipo(int id, String nombre, String nombreCorto, String siglas, String escudoUrl) {
}
