package com.futbot.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

// Clientes HTTP con tiempo máximo: un proveedor colgado no debe dejar colgado al chat
public final class ClienteHttp {

    private static final Duration CONEXION = Duration.ofSeconds(5);

    private ClienteHttp() {
    }

    public static RestClient.Builder conEspera(Duration lectura) {
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(CONEXION).build());
        fabrica.setReadTimeout(lectura);
        return RestClient.builder().requestFactory(fabrica);
    }
}
