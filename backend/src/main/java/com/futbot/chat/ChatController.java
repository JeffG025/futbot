package com.futbot.chat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// Endpoint del widget: recibe el mensaje del usuario y devuelve la respuesta del bot
@RestController
public class ChatController {

    static final int MAX_MENSAJE = 500;

    // Solo se aceptan ids con la forma de los que reparte este servidor: con "1" dos personas compartirían charla
    private static final Pattern ID_SESION = Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");

    private final ChatService chat;
    private final HerramientasFutbol herramientas;

    public ChatController(ChatService chat, HerramientasFutbol herramientas) {
        this.chat = chat;
        this.herramientas = herramientas;
    }

    public record PeticionChat(String sesionId, String mensaje) {
    }

    public record RespuestaWidget(String sesionId, String respuesta, String proveedorDatos, List<Consulta> consultas) {
    }

    @PostMapping("/api/chat")
    public RespuestaWidget conversar(@RequestBody PeticionChat peticion) {
        if (peticion.mensaje() == null || peticion.mensaje().isBlank()) {
            throw new IllegalArgumentException("El mensaje no puede estar vacío");
        }
        String mensaje = peticion.mensaje().strip();
        if (mensaje.length() > MAX_MENSAJE) {
            throw new IllegalArgumentException("El mensaje es muy largo: escribe hasta %d caracteres".formatted(MAX_MENSAJE));
        }
        String sesionId = peticion.sesionId() != null && ID_SESION.matcher(peticion.sesionId()).matches()
                ? peticion.sesionId()
                : UUID.randomUUID().toString();
        RespuestaChat respuesta = chat.conversar(sesionId, mensaje);
        return new RespuestaWidget(sesionId, respuesta.texto(), herramientas.nombreProveedor(), respuesta.consultas());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> peticionInvalida(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> cuerpoIlegible() {
        return ResponseEntity.badRequest().body(Map.of("error", "No se entendió la petición"));
    }

    @ExceptionHandler(ChatException.class)
    public ResponseEntity<Map<String, String>> errorDeChat(ChatException e) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("error", e.getMessage()));
    }
}
