package com.futbot.futbol;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NombresEquipoTest {

    private static final List<String> EQUIPOS = List.of(
            "Manchester United", "Manchester City", "Real Madrid", "Atletico Madrid", "Real Sociedad", "Barcelona",
            "Athletic Club", "Paris Saint Germain", "Club America", "Leicester", "Leon", "Cultural Leonesa");

    @ParameterizedTest
    @CsvSource({
            "Manchester City, Manchester City", "Man City, Manchester City", "man united, Manchester United",
            "Atlético de Madrid, Atletico Madrid", "Atleti, Atletico Madrid", "Real Madrid, Real Madrid",
            "Madrid, Real Madrid", "la Real Sociedad, Real Sociedad", "Barça, Barcelona", "PSG, Paris Saint Germain",
            "América, Club America", "León, Leon"})
    void encuentraAlEquipoCorrecto(String buscado, String esperado) {
        assertThat(NombresEquipo.mejores(buscado, EQUIPOS, e -> NombresEquipo.parecido(buscado, e)))
                .containsExactly(esperado);
    }

    @Test
    void avisaCuandoHayDosPosibles() {
        assertThat(NombresEquipo.mejores("Manchester", EQUIPOS, e -> NombresEquipo.parecido("Manchester", e)))
                .containsExactly("Manchester United", "Manchester City");
    }

    @ParameterizedTest
    @CsvSource({"Boca Juniors", "xyz", "'¡!'"})
    void noInventaParecidos(String buscado) {
        assertThat(NombresEquipo.mejores(buscado, EQUIPOS, e -> NombresEquipo.parecido(buscado, e))).isEmpty();
    }
}
