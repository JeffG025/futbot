package com.futbot.chat;

import java.util.List;

// Texto para el usuario y las consultas que lo respaldan
public record RespuestaChat(String texto, List<Consulta> consultas) {
}
