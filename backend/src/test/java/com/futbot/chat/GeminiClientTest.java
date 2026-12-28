package com.futbot.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.futbot.ServidorFalso;

import tools.jackson.databind.JsonNode;

class GeminiClientTest {

    private static final String BIEN = """
            {"candidates":[{"content":{"role":"model","parts":[{"text":"Hola"}]}}]}""";

    private final ServidorFalso google = new ServidorFalso();
    private final GeminiClient gemini = new GeminiClient("clave-de-prueba", "modelo", google.url(), 1);

    @AfterEach
    void apagar() {
        google.close();
    }

    private JsonNode generar() {
        return gemini.generar("prompt", List.of(), List.of());
    }

    @Test
    void reintentaCuandoGoogleEstaOcupado() {
        google.responder("generateContent", 503, "{}").responder("generateContent", 500, "{}").responder("generateContent", BIEN);
        assertThat(generar().path("parts").path(0).path("text").asString()).isEqualTo("Hola");
        assertThat(google.peticiones).hasSize(3);
    }

    @Test
    void noInsisteCuandoSeAcaboLaCuota() {
        google.responder("generateContent", 429, "{\"error\":{\"message\":\"quota for project 12345\"}}");
        assertThatThrownBy(this::generar).isInstanceOf(ChatException.class)
                .hasMessageContaining("límite de consultas").hasMessageNotContaining("12345");
        assertThat(google.peticiones).hasSize(1);
    }

    @Test
    void unaRespuestaBloqueadaEsUnErrorClaro() {
        google.responder("generateContent", "{\"candidates\":[{\"finishReason\":\"SAFETY\",\"content\":{\"role\":\"model\"}}]}");
        assertThatThrownBy(this::generar).isInstanceOf(ChatException.class).hasMessageContaining("no generó una respuesta");
    }

    @Test
    void laClaveViajaEnLaCabeceraYNoEnLaDireccion() {
        google.responder("generateContent", BIEN);
        generar();
        assertThat(google.claves).containsExactly("clave-de-prueba");
        assertThat(google.peticiones.getFirst()).doesNotContain("clave-de-prueba");
    }
}
