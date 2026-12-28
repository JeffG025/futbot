package com.futbot;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.futbot.chat.GeminiClient;

import tools.jackson.databind.json.JsonMapper;

// La aplicación completa con el modelo simulado; las propiedades tapan las claves locales de quien la corra
@SpringBootTest(properties = {
        "futbol.provider=mock", "gemini.api.key=", "futbot.cors.origins=https://sitio.ejemplo",
        "futbot.datos-crudos.enabled=false", "futbot.ratelimit.por-minuto=1000"})
@AutoConfigureMockMvc
class ApiTest {

    private static final String SESION = "0b5f6f0e-6f0a-4c1d-9a37-0a4a7c0f9d11";

    @Autowired
    private MockMvc web;

    @MockitoBean
    private GeminiClient gemini;

    @BeforeEach
    void modeloSimulado() {
        when(gemini.generar(any(), any(), any())).thenReturn(
                JsonMapper.shared().readTree("{\"role\":\"model\",\"parts\":[{\"text\":\"¡Hola!\"}]}"));
    }

    private ResultActions preguntar(String cuerpo) throws Exception {
        return web.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    @Test
    void contestaYConservaLaSesion() throws Exception {
        preguntar("{\"sesionId\":\"" + SESION + "\",\"mensaje\":\"Hola\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.sesionId").value(SESION))
                .andExpect(jsonPath("$.respuesta").value("¡Hola!"))
                .andExpect(jsonPath("$.consultas").isEmpty());
    }

    @Test
    void cambiaLosIdsDeSesionInventados() throws Exception {
        preguntar("{\"sesionId\":\"1\",\"mensaje\":\"Hola\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.sesionId").value(not("1")));
    }

    @Test
    void rechazaMensajesVaciosLargosOIlegibles() throws Exception {
        preguntar("{\"mensaje\":\"  \"}").andExpect(status().isBadRequest());
        preguntar("{\"mensaje\":\"" + "a".repeat(501) + "\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("500")));
        preguntar("{esto no es json").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
    }

    @Test
    void soloLosSitiosAutorizadosPuedenUsarElWidget() throws Exception {
        web.perform(options("/api/chat").header("Origin", "https://sitio.ejemplo").header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", "https://sitio.ejemplo"));
        web.perform(options("/api/chat").header("Origin", "https://otro.ejemplo").header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    void losDatosCrudosEstanApagadosDeFabrica() throws Exception {
        web.perform(get("/api/futbol/competiciones")).andExpect(status().isNotFound());
    }
}
