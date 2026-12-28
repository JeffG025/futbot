package com.futbot.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.futbot.futbol.mock.MockFootballProvider;
import com.futbot.futbol.modelo.Equipo;
import com.futbot.futbol.modelo.Partido;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class HerramientasFutbolTest {

    private final ObjectMapper mapper = JsonMapper.shared();
    private final Clock reloj = Clock.fixed(Instant.parse("2024-12-16T04:00:00Z"), ZoneId.of("America/Mexico_City"));
    private int limitePedido;

    private final HerramientasFutbol herramientas = new HerramientasFutbol(new MockFootballProvider() {
        @Override
        public List<Partido> partidosPorFecha(LocalDate fecha, String competicion) {
            return List.of(new Partido(1, Instant.parse("2024-12-16T02:00:00Z"), "Liga MX Apertura", null,
                    "Club America", fecha.toString(), 1, 1, "FINISHED"));
        }

        @Override
        public List<Partido> partidosDeEquipo(int equipoId, boolean proximos, int limite) {
            limitePedido = limite;
            return List.of();
        }

        @Override
        public List<Equipo> buscarEquipo(String texto) {
            throw new IllegalStateException("jdbc://interno/clave=secreta");
        }
    }, mapper, reloj);

    private Map<String, Object> ejecutar(String nombre, String args) {
        return herramientas.ejecutar(nombre, mapper.readTree(args));
    }

    @Test
    void todasLasHerramientasDeclaradasExisten() {
        assertThat(herramientas.declaraciones()).hasSize(15).allSatisfy(h ->
                assertThat(String.valueOf(ejecutar((String) h.get("name"), "{}").get("error"))).doesNotContain("desconocida"));
    }

    @Test
    void entregaLaHoraDelSitioYNoLaUtc() {
        assertThat(ejecutar("obtener_partidos", "{}").get("resultado").toString())
                .contains("\"fechaLocal\":\"2024-12-15 20:00\"", "\"visitante\":\"2024-12-15\"").doesNotContain("fechaUtc");
    }

    @Test
    void losErroresInternosNoLleganAlUsuario() {
        assertThat(ejecutar("buscar_equipo", "{\"nombre\":\"x\"}")).containsExactly(Map.entry("error", "No se pudo hacer la consulta"));
    }

    @Test
    void avisaSiFaltaUnDatoOLaFechaEstaMal() {
        assertThat(ejecutar("obtener_tabla", "{}").get("error").toString()).contains("competicion");
        assertThat(ejecutar("obtener_partidos_jornada", "{\"competicion\":\"PD\"}").get("error").toString()).contains("jornada");
        assertThat(ejecutar("obtener_partidos", "{\"fecha\":\"ayer\"}").get("error").toString()).contains("AAAA-MM-DD");
    }

    @Test
    void aceptaNumerosEscritosComoTextoYLimitaCuantosPartidosPide() {
        ejecutar("partidos_de_equipo", "{\"equipo_id\":\"86\",\"proximos\":true,\"limite\":500}");
        assertThat(limitePedido).isEqualTo(10);
        ejecutar("partidos_de_equipo", "{\"equipo_id\":86,\"proximos\":true}");
        assertThat(limitePedido).isEqualTo(5);
    }
}
