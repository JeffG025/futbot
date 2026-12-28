package com.futbot.futbol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.futbot.ServidorFalso;
import com.futbot.futbol.footballdata.FootballDataOrgClient;
import com.futbot.futbol.modelo.Partido;
import com.futbot.futbol.modelo.PosicionTabla;
import com.futbot.futbol.modelo.Tabla;

class FootballDataOrgClientTest {

    private final ServidorFalso api = new ServidorFalso();
    private final FootballDataOrgClient cliente = new FootballDataOrgClient("clave", api.url());

    @AfterEach
    void apagar() {
        api.close();
    }

    private static String tabla(String tipo, String grupo, String equipo) {
        return "{\"type\":\"%s\",\"group\":\"%s\",\"table\":[{\"position\":1,\"team\":{\"shortName\":\"%s\"},\"playedGames\":3}]}"
                .formatted(tipo, grupo, equipo);
    }

    private void tablas(LocalDate inicio, String... tablas) {
        api.responder("/standings", "{\"competition\":{\"name\":\"Liga\"},\"season\":{\"startDate\":\"%s\",\"endDate\":\"%s\"},\"standings\":[%s]}"
                .formatted(inicio, inicio.plusMonths(9), String.join(",", tablas)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PD/../../teams/86", "PD?x=1", "{id}", "", "LaLigaEspañola"})
    void elCodigoDeLigaNoPuedeCambiarLaRuta(String codigo) {
        assertThatThrownBy(() -> cliente.tabla(codigo, null, null)).isInstanceOf(FutbolApiException.class);
        assertThat(api.peticiones).isEmpty();
    }

    @Test
    void soloUsaLaTablaGeneral() {
        tablas(LocalDate.of(2024, 8, 15), tabla("TOTAL", "Matchday", "Barça"), tabla("HOME", "Matchday", "Local"));
        Tabla tabla = cliente.tabla("pd", 2024, null);
        assertThat(tabla.temporada()).isEqualTo("2024-25");
        assertThat(tabla.posiciones()).extracting(PosicionTabla::grupo, PosicionTabla::equipo)
                .containsExactly(tuple(null, "Barça"));
    }

    @Test
    void separaLosGruposCuandoHayVarios() {
        tablas(LocalDate.of(2024, 8, 15), tabla("TOTAL", "Group A", "Bayern"), tabla("TOTAL", "Group B", "Arsenal"));
        assertThat(cliente.tabla("CL", 2024, null).posiciones()).extracting(PosicionTabla::grupo).containsExactly("Group A", "Group B");
    }

    @Test
    void enPretemporadaCorrigeLaTemporadaDeLosDatos() {
        LocalDate manana = LocalDate.now().plusDays(1);
        tablas(manana, tabla("TOTAL", "", "Barça"));
        assertThat(cliente.tabla("PD", null, null).temporada()).startsWith(String.valueOf(manana.getYear() - 1));
    }

    @Test
    void unRivalPorDefinirNoRompeElCalendario() {
        api.responder("/matches", "{\"matches\":[{\"id\":1,\"utcDate\":\"2026-05-30T19:00:00Z\",\"homeTeam\":{\"name\":null,\"shortName\":null},\"awayTeam\":{\"name\":\"Arsenal FC\"},\"score\":{},\"status\":\"TIMED\"}]}");
        assertThat(cliente.partidosPorFecha(LocalDate.of(2026, 5, 30), null)).extracting(Partido::local, Partido::visitante)
                .containsExactly(tuple("por definir", "Arsenal FC"));
    }

    @Test
    void explicaElLimiteDelPlan() {
        api.responder("/standings", 403, "{\"message\":\"The resource you are looking for is restricted\"}");
        assertThatThrownBy(() -> cliente.tabla("PD", 2008, null)).hasMessageContaining("plan de pago").hasMessageNotContaining("resource");
    }
}
