package com.futbot.chat;

import java.util.Map;

// Una búsqueda que hizo el bot para contestar: qué herramienta usó, con qué datos y si encontró algo
public record Consulta(String herramienta, Map<String, Object> argumentos, boolean encontrada) {
}
