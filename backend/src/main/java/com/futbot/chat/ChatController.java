package com.futbot.chat;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// Endpoint del widget: recibe el mensaje del usuario y devuelve la respuesta del bot
@RestController
public class ChatController {

    private final ChatService chat;
    private final HerramientasFutbol herramientas;

    public ChatController(ChatService chat, HerramientasFutbol herramientas) {
        this.chat = chat;
        this.herramientas = herramientas;
    }

    public record PeticionChat(String sesionId, String mensaje) {
    }

    @PostMapping("/api/chat")
    public Map<String, String> conversar(@RequestBody PeticionChat peticion) {
        if (peticion.mensaje() == null || peticion.mensaje().isBlank()) {
            throw new IllegalArgumentException("El mensaje no puede estar vacío");
        }
        String sesionId = peticion.sesionId() != null && !peticion.sesionId().isBlank()
                ? peticion.sesionId()
                : UUID.randomUUID().toString();
        String respuesta = chat.conversar(sesionId, peticion.mensaje().strip());
        return Map.of(
                "sesionId", sesionId,
                "respuesta", respuesta,
                "proveedorDatos", herramientas.nombreProveedor());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> peticionInvalida(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(ChatException.class)
    public ResponseEntity<Map<String, String>> errorDeChat(ChatException e) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("error", e.getMessage()));
    }
}
