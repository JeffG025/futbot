package com.futbot.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.futbot.futbol.mock.MockFootballProvider;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class ChatServiceTest {

    private static final String CHARLA = "charla";

    private final ObjectMapper mapper = JsonMapper.shared();
    // 04:00 UTC del 28 es todavía la noche del 27 en México
    private final Clock reloj = Clock.fixed(Instant.parse("2026-12-28T04:00:00Z"), ZoneId.of("America/Mexico_City"));
    private final GeminiFalso gemini = new GeminiFalso();
    private final ChatService chat = new ChatService(gemini,
            new HerramientasFutbol(new MockFootballProvider(), mapper, reloj), mapper, reloj);

    // Contesta con un guion y guarda lo que recibió en cada turno
    private class GeminiFalso extends GeminiClient {
        private final Deque<String> guion = new ArrayDeque<>();
        private final List<List<Map<String, Object>>> recibido = new ArrayList<>();
        private String prompt;

        GeminiFalso() {
            super("", "", "http://localhost", 0);
        }

        @Override
        public JsonNode generar(String systemPrompt, List<Map<String, Object>> contents, List<Map<String, Object>> tools) {
            prompt = systemPrompt;
            recibido.add(List.copyOf(contents));
            String siguiente = guion.size() > 1 ? guion.poll() : guion.peek();
            if ("falla".equals(siguiente)) {
                throw new ChatException("Google no contesta");
            }
            return mapper.readTree("{\"role\":\"model\",\"parts\":[" + siguiente + "]}");
        }

        List<Map<String, Object>> ultimo() {
            return recibido.getLast();
        }
    }

    private static String texto(String texto) {
        return "{\"text\":\"" + texto + "\"}";
    }

    private static String llamada(String nombre, String args) {
        return "{\"functionCall\":{\"name\":\"" + nombre + "\",\"args\":" + args + "}}";
    }

    @Test
    void consultaLosDatosAntesDeContestarYDiceQueConsulto() {
        gemini.guion.addAll(List.of(llamada("obtener_tabla", "{\"competicion\":\"PD\"}"), texto("Va líder el Madrid")));

        RespuestaChat respuesta = chat.conversar(CHARLA, "¿Quién va primero?");

        assertThat(respuesta.texto()).isEqualTo("Va líder el Madrid");
        assertThat(respuesta.consultas()).containsExactly(
                new Consulta("obtener_tabla", Map.of("competicion", "PD"), true));
        assertThat(gemini.ultimo().getLast().toString()).contains("functionResponse", "Real Madrid", "2025-26");
    }

    @Test
    void marcaLasConsultasQueNoEncontraronNada() {
        gemini.guion.addAll(List.of(llamada("obtener_tabla", "{\"competicion\":\"PL\"}"), texto("No tengo esa liga")));
        assertThat(chat.conversar(CHARLA, "¿Y la Premier?").consultas()).extracting(Consulta::encontrada).containsExactly(false);
    }

    @Test
    void unFalloAMediasNoRompeLaCharla() {
        gemini.guion.addAll(List.of(texto("Hola"), llamada("listar_competiciones", "{}"), "falla", texto("Ya volví")));
        chat.conversar(CHARLA, "Primera");
        assertThatThrownBy(() -> chat.conversar(CHARLA, "La que falla")).isInstanceOf(ChatException.class);
        chat.conversar(CHARLA, "Tercera");

        assertThat(gemini.ultimo()).extracting(c -> c.get("role")).containsExactly("user", "model", "user");
        assertThat(gemini.ultimo().toString()).doesNotContain("La que falla");
    }

    @Test
    void recuerdaLaCharlaPeroNoLaMezclaConOtra() {
        gemini.guion.add(texto("Bien"));
        chat.conversar(CHARLA, "Háblame de La Liga");
        chat.conversar(CHARLA, "¿Y sus goleadores?");
        assertThat(gemini.ultimo().toString()).contains("Háblame de La Liga");

        chat.conversar("otra", "Hola");
        assertThat(gemini.ultimo()).hasSize(1);
    }

    @Test
    void unModeloQueNoParaDeConsultarTieneTope() {
        gemini.guion.add(String.join(",", llamada("listar_competiciones", "{}"), llamada("listar_competiciones", "{}"),
                llamada("listar_competiciones", "{}")));
        RespuestaChat respuesta = chat.conversar(CHARLA, "Todo");
        assertThat(gemini.recibido).hasSize(5);
        assertThat(respuesta.consultas()).hasSize(8);
        assertThat(respuesta.texto()).contains("reformular");
    }

    @Test
    void elHistorialNoCreceSinFinYEmpiezaConUnaPregunta() {
        gemini.guion.add(texto("Bien"));
        for (int i = 0; i < 40; i++) {
            chat.conversar(CHARLA, "Pregunta " + i);
        }
        assertThat(gemini.ultimo()).hasSizeLessThanOrEqualTo(31);
        assertThat(gemini.ultimo().getFirst()).containsEntry("role", "user");
    }

    @Test
    void noMuestraElRazonamientoDelModelo() {
        gemini.guion.add("{\"text\":\"pensando\",\"thought\":true}," + texto("Respuesta"));
        assertThat(chat.conversar(CHARLA, "Hola").texto()).isEqualTo("Respuesta");
    }

    @Test
    void usaElDiaDelSitioYNoElDelServidor() {
        gemini.guion.add(texto("Bien"));
        chat.conversar(CHARLA, "¿Qué hay hoy?");
        assertThat(gemini.prompt).contains("Hoy es 2026-12-27");
    }
}
