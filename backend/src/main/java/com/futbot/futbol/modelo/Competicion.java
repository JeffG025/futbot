package com.futbot.futbol.modelo;

// Competición disponible en el proveedor (codigo p. ej. "PD" = La Liga)
public record Competicion(String codigo, String nombre, String pais, String emblemaUrl) {
}
