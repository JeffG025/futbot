package com.futbot.futbol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.futbot.ServidorFalso;
import com.futbot.futbol.apifootball.ApiFootballClient;
import com.futbot.futbol.modelo.Equipo;
import com.futbot.futbol.modelo.GolPartido;
import com.futbot.futbol.modelo.Partido;
import com.futbot.futbol.modelo.PosicionTabla;

class ApiFootballClientTest {

    private final ServidorFalso api = new ServidorFalso();
    private final ApiFootballClient cliente = new ApiFootballClient("clave", 2024, api.url());

    @AfterEach
    void apagar() {
        api.close();
    }

    private static String respuesta(String... elementos) {
        return "{\"errors\":[],\"response\":[" + String.join(",", elementos) + "]}";
    }

    private static String partido(int id, int liga, String ronda, String local, String visitante) {
        return """
                {"fixture":{"id":%d,"date":"2023-09-30T02:00:00+00:00","status":{"short":"FT"}},
                 "league":{"id":%d,"name":"Liga","round":"%s"},
                 "teams":{"home":{"name":"%s"},"away":{"name":"%s"}},"goals":{"home":1,"away":0}}"""
                .formatted(id, liga, ronda, local, visitante);
    }

    private static String fila(String grupo, int lugar, String equipo) {
        return "{\"rank\":%d,\"group\":\"%s\",\"team\":{\"name\":\"%s\"},\"points\":10,\"all\":{\"played\":5,\"goals\":{}}}"
                .formatted(lugar, grupo, equipo);
    }

    private static String tabla(String... grupos) {
        return respuesta("{\"league\":{\"standings\":["
                + Stream.of(grupos).map(g -> "[" + g + "]").collect(Collectors.joining(",")) + "]}}");
    }

    private void temporadaLigaMx() {
        api.responder("/fixtures?league=262", respuesta(
                partido(1, 262, "Apertura - 10", "Club America", "Pumas"),
                partido(2, 262, "Clausura - 10", "Atlas", "Club America"),
                partido(3, 262, "Apertura - Quarter-finals", "Club America", "Leon")));
    }

    @Test
    void noMezclaElAperturaConElClausura() {
        temporadaLigaMx();
        assertThat(cliente.partidosPorJornada("MXA", 10, 2023)).extracting(Partido::id).containsExactly(1L);
        assertThat(cliente.partidosPorJornada("MXC", 10, 2023)).extracting(Partido::id).containsExactly(2L);
        assertThat(cliente.partidosPorJornada("MX", 10, 2023)).extracting(Partido::competicion)
                .containsExactly("Liga Apertura", "Liga Clausura");
    }

    @Test
    void pideAclararElTorneoSiHayDosPartidosPosibles() {
        temporadaLigaMx();
        assertThatThrownBy(() -> cliente.golesDePartido("MX", 10, "América", 2023))
                .isInstanceOf(FutbolApiException.class).hasMessageContainingAll("Pumas", "Atlas", "MXA");
    }

    @Test
    void losOctavosNoSonLaJornadaDieciseis() {
        api.responder("/fixtures?league=2&", respuesta(
                partido(1, 2, "Round of 16", "Porto", "Arsenal"), partido(2, 2, "League Stage - 16", "Milan", "Inter")));
        assertThat(cliente.partidosPorJornada("CL", 16, 2023)).extracting(Partido::id).containsExactly(2L);
    }

    @Test
    void entregaTodasLasTablasDeUnaLigaConConferencias() {
        api.responder("/standings", tabla(
                fila("Eastern Conference", 1, "Cincinnati"), fila("Western Conference", 1, "St. Louis")));
        assertThat(cliente.tabla("MLS", 2023, null).posiciones()).extracting(PosicionTabla::grupo, PosicionTabla::equipo)
                .containsExactly(tuple("Eastern Conference", "Cincinnati"),
                        tuple("Western Conference", "St. Louis"));
    }

    @Test
    void laTablaDelClausuraNoTraeLaDelApertura() {
        api.responder("/standings", tabla(fila("Liga MX: Clausura", 1, "Cruz Azul"), fila("Liga MX: Apertura", 1, "America")));
        assertThat(cliente.tabla("MXA", 2023, null).posiciones()).extracting(PosicionTabla::equipo).containsExactly("America");
    }

    @Test
    void losPenalesFalladosYLaTandaNoSonGoles() {
        api.responder("/fixtures?league=39", respuesta(partido(7, 39, "Regular Season - 3", "Arsenal", "Fulham")));
        api.responder("/fixtures/events", respuesta(
                "{\"time\":{\"elapsed\":45,\"extra\":2},\"team\":{\"name\":\"Arsenal\"},\"player\":{\"name\":\"Saka\"},\"detail\":\"Penalty\"}",
                "{\"time\":{\"elapsed\":60},\"team\":{\"name\":\"Fulham\"},\"player\":{\"name\":\"Falló\"},\"detail\":\"Missed Penalty\"}",
                "{\"time\":{\"elapsed\":120},\"team\":{\"name\":\"Fulham\"},\"player\":{\"name\":\"Tanda\"},\"detail\":\"Penalty\",\"comments\":\"Penalty Shootout\"}"));
        assertThat(cliente.golesDePartido("PL", 3, "Arsenal", 2023).goles())
                .containsExactly(new GolPartido("Arsenal", "Saka", "45+2", "penal"));
    }

    @Test
    void emparejaLasEstadisticasPorNombreAunqueLleguenEnOtroOrden() {
        api.responder("/fixtures?league=39", respuesta(partido(7, 39, "Regular Season - 3", "Arsenal", "Fulham")));
        api.responder("/fixtures/statistics", respuesta(
                "{\"team\":{\"name\":\"Fulham\"},\"statistics\":[{\"type\":\"Fouls\",\"value\":9},{\"type\":\"Ball Possession\",\"value\":\"30%\"}]}",
                "{\"team\":{\"name\":\"Arsenal\"},\"statistics\":[{\"type\":\"Ball Possession\",\"value\":\"70%\"},{\"type\":\"Fouls\",\"value\":null}]}"));
        assertThat(cliente.estadisticasPartido("PL", 3, "Arsenal", 2023).estadisticas())
                .extracting(e -> e.nombre() + " " + e.local() + "-" + e.visitante())
                .containsExactly("Ball Possession 70%-30%", "Fouls --9");
    }

    @Test
    void buscaSinAcentosYPoneAlMasParecidoPrimero() {
        api.responder("/teams", respuesta("{\"team\":{\"id\":1,\"name\":\"Cultural Leonesa\"}}", "{\"team\":{\"id\":2,\"name\":\"Leon\"}}"));
        assertThat(cliente.buscarEquipo("León")).extracting(Equipo::nombre).containsExactly("Leon", "Cultural Leonesa");
        assertThat(api.peticiones).containsExactly("/teams?search=leon");
    }

    @Test
    void siElNombreCompletoNoDaNadaBuscaPorApellidoYEligeAlCorrecto() {
        api.responder("search=santiago", respuesta());
        api.responder("search=gimenez", respuesta(
                "{\"player\":{\"name\":\"M. Giménez\",\"firstname\":\"Milton\",\"lastname\":\"Giménez\"},\"statistics\":[{}]}",
                "{\"player\":{\"name\":\"S. Giménez\",\"firstname\":\"Santiago Tomás\",\"lastname\":\"Giménez\"},\"statistics\":[{}]}"));
        assertThat(cliente.estadisticasJugador("Santiago Giménez", "MXA", 2022).nombre()).isEqualTo("S. Giménez");
    }

    @Test
    void noRepiteUnaConsultaQueYaHizo() {
        temporadaLigaMx();
        api.responder("/fixtures/events", respuesta());
        cliente.partidosPorJornada("MXA", 10, 2023);
        cliente.partidosPorJornada("MXC", 3, 2023);
        cliente.golesDePartido("MXA", 10, "América", 2023);
        assertThat(api.peticiones).hasSize(2);
    }

    @Test
    void laTemporadaSaleDeLaFecha() {
        api.responder("/fixtures?date", respuesta());
        cliente.partidosPorFecha(LocalDate.of(2024, 3, 2), "MXC");
        cliente.partidosPorFecha(LocalDate.of(2024, 3, 2), "MLS");
        assertThat(api.peticiones).satisfiesExactly(
                a -> assertThat(a).contains("league=262&season=2023"), b -> assertThat(b).contains("league=253&season=2024"));
    }

    @Test
    void losErroresDelProveedorSeExplicanSinDetallesInternos() {
        api.responder("/standings", "{\"errors\":{\"plan\":\"Free plans do not have access to this season, try from 2022 to 2024.\"},\"response\":[]}");
        assertThatThrownBy(() -> cliente.tabla("PL", 2010, null)).hasMessage("Ese dato solo está disponible para las temporadas 2022 a 2024");
        api.responder("/teams", 500, "{\"trace\":\"interno\"}");
        assertThatThrownBy(() -> cliente.buscarEquipo("Arsenal")).hasMessageNotContaining("teams").hasMessageNotContaining("500");
    }
}
