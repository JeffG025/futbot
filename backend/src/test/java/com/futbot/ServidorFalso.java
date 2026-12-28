package com.futbot;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

// Hace de proveedor externo: contesta lo que se le indique y anota qué le pidieron
public class ServidorFalso implements AutoCloseable {

    private record Respuesta(int estado, String cuerpo) {
    }

    private final HttpServer servidor;
    private final Map<String, Deque<Respuesta>> respuestas = new LinkedHashMap<>();
    public final List<String> peticiones = new CopyOnWriteArrayList<>();
    public final List<String> claves = new CopyOnWriteArrayList<>();

    public ServidorFalso() {
        try {
            servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        servidor.createContext("/", this::atender);
        servidor.start();
    }

    public String url() {
        return "http://localhost:" + servidor.getAddress().getPort();
    }

    // Respuesta para las rutas que contengan el texto; varias seguidas se entregan en orden y la última se repite
    public ServidorFalso responder(String ruta, int estado, String cuerpo) {
        respuestas.computeIfAbsent(ruta, r -> new ArrayDeque<>()).add(new Respuesta(estado, cuerpo));
        return this;
    }

    public ServidorFalso responder(String ruta, String cuerpo) {
        return responder(ruta, 200, cuerpo);
    }

    private void atender(HttpExchange peticion) throws IOException {
        String ruta = peticion.getRequestURI().toString();
        peticiones.add(ruta);
        claves.add(String.valueOf(peticion.getRequestHeaders().getFirst("x-goog-api-key")));
        peticion.getRequestBody().readAllBytes();
        Respuesta respuesta = respuestas.entrySet().stream()
                .filter(r -> ruta.contains(r.getKey()))
                .map(r -> r.getValue().size() > 1 ? r.getValue().poll() : r.getValue().peek())
                .findFirst()
                .orElse(new Respuesta(404, "{}"));
        byte[] cuerpo = respuesta.cuerpo().getBytes(StandardCharsets.UTF_8);
        peticion.getResponseHeaders().add("Content-Type", "application/json");
        peticion.sendResponseHeaders(respuesta.estado(), cuerpo.length);
        peticion.getResponseBody().write(cuerpo);
        peticion.close();
    }

    @Override
    public void close() {
        servidor.stop(0);
    }
}
