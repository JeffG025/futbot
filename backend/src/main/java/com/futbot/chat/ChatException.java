package com.futbot.chat;

// Error al conversar con el modelo de IA
public class ChatException extends RuntimeException {

    public ChatException(String mensaje) {
        super(mensaje);
    }

    public ChatException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
