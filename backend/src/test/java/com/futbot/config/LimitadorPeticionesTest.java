package com.futbot.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class LimitadorPeticionesTest {

    private static boolean pasa(LimitadorPeticiones limitador, String metodo, String ip, String reenviada)
            throws IOException {
        MockHttpServletRequest peticion = new MockHttpServletRequest(metodo, "/api/chat");
        peticion.setRemoteAddr(ip);
        if (reenviada != null) {
            peticion.addHeader("X-Forwarded-For", reenviada);
        }
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        boolean pasa = limitador.preHandle(peticion, respuesta, new Object());
        assertThat(respuesta.getStatus()).isEqualTo(pasa ? 200 : 429);
        return pasa;
    }

    @Test
    void cortaAlPasarElTopePorMinutoSoloAEsaIp() throws IOException {
        LimitadorPeticiones limitador = new LimitadorPeticiones(2, 100, 100, 0);
        assertThat(pasa(limitador, "POST", "1.1.1.1", null)).isTrue();
        assertThat(pasa(limitador, "POST", "1.1.1.1", null)).isTrue();
        assertThat(pasa(limitador, "POST", "1.1.1.1", null)).isFalse();
        assertThat(pasa(limitador, "POST", "2.2.2.2", null)).isTrue();
    }

    @Test
    void cambiarLaCabeceraNoEvitaElTope() throws IOException {
        LimitadorPeticiones limitador = new LimitadorPeticiones(1, 100, 100, 0);
        assertThat(pasa(limitador, "POST", "1.1.1.1", "9.9.9.1")).isTrue();
        assertThat(pasa(limitador, "POST", "1.1.1.1", "9.9.9.2")).isFalse();
    }

    @Test
    void detrasDeUnProxyUsaLaIpQueAgregoElProxy() throws IOException {
        LimitadorPeticiones limitador = new LimitadorPeticiones(1, 100, 100, 1);
        assertThat(pasa(limitador, "POST", "10.0.0.1", "falsa1, 5.5.5.5")).isTrue();
        assertThat(pasa(limitador, "POST", "10.0.0.1", "falsa2, 5.5.5.5")).isFalse();
        assertThat(pasa(limitador, "POST", "10.0.0.1", "falsa1, 6.6.6.6")).isTrue();
    }

    @Test
    void laConsultaPreviaDelNavegadorNoGastaPreguntas() throws IOException {
        LimitadorPeticiones limitador = new LimitadorPeticiones(1, 100, 100, 0);
        assertThat(pasa(limitador, "OPTIONS", "1.1.1.1", null)).isTrue();
        assertThat(pasa(limitador, "OPTIONS", "1.1.1.1", null)).isTrue();
        assertThat(pasa(limitador, "POST", "1.1.1.1", null)).isTrue();
    }

    @Test
    void elTopeTotalCortaAunqueSeanMuchasIps() throws IOException {
        LimitadorPeticiones limitador = new LimitadorPeticiones(10, 100, 3, 0);
        for (int i = 1; i <= 3; i++) {
            assertThat(pasa(limitador, "POST", "1.1.1." + i, null)).isTrue();
        }
        assertThat(pasa(limitador, "POST", "1.1.1.4", null)).isFalse();
    }
}
