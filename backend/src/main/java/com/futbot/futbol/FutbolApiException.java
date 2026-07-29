package com.futbot.futbol;

// Error al consultar el proveedor de datos de fútbol
public class FutbolApiException extends RuntimeException {

    public FutbolApiException(String mensaje) {
        super(mensaje);
    }

    public FutbolApiException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
