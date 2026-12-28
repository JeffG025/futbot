package com.futbot.futbol;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Datos en crudo para revisar un proveedor; apagado por defecto porque gasta la misma cuota que el chat
@RestController
@ConditionalOnProperty(name = "futbot.datos-crudos.enabled", havingValue = "true")
@RequestMapping("/api/futbol")
public class FutbolController {

    private final FootballDataProvider provider;

    public FutbolController(FootballDataProvider provider) {
        this.provider = provider;
    }

    @GetMapping("/competiciones")
    public Map<String, Object> competiciones() {
        return respuesta(provider.competiciones());
    }

    @GetMapping("/partidos")
    public Map<String, Object> partidos(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) String competicion) {
        LocalDate dia = fecha != null ? fecha : LocalDate.now();
        return respuesta(provider.partidosPorFecha(dia, competicion));
    }

    @GetMapping("/tabla/{competicion}")
    public Map<String, Object> tabla(
            @PathVariable String competicion,
            @RequestParam(required = false) Integer temporada,
            @RequestParam(required = false) Integer jornada) {
        return respuesta(provider.tabla(competicion, temporada, jornada));
    }

    @GetMapping("/jornada/{competicion}/{jornada}")
    public Map<String, Object> partidosPorJornada(
            @PathVariable String competicion,
            @PathVariable int jornada,
            @RequestParam(required = false) Integer temporada) {
        return respuesta(provider.partidosPorJornada(competicion, jornada, temporada));
    }

    @GetMapping("/goles-partido/{competicion}/{jornada}")
    public Map<String, Object> golesDePartido(
            @PathVariable String competicion,
            @PathVariable int jornada,
            @RequestParam String equipo,
            @RequestParam(required = false) Integer temporada) {
        return respuesta(provider.golesDePartido(competicion, jornada, equipo, temporada));
    }

    @GetMapping("/alineaciones/{competicion}/{jornada}")
    public Map<String, Object> alineaciones(
            @PathVariable String competicion,
            @PathVariable int jornada,
            @RequestParam String equipo,
            @RequestParam(required = false) Integer temporada) {
        return respuesta(provider.alineaciones(competicion, jornada, equipo, temporada));
    }

    @GetMapping("/estadisticas-partido/{competicion}/{jornada}")
    public Map<String, Object> estadisticasPartido(
            @PathVariable String competicion,
            @PathVariable int jornada,
            @RequestParam String equipo,
            @RequestParam(required = false) Integer temporada) {
        return respuesta(provider.estadisticasPartido(competicion, jornada, equipo, temporada));
    }

    @GetMapping("/historial")
    public Map<String, Object> historial(@RequestParam String equipoA, @RequestParam String equipoB) {
        return respuesta(provider.historial(equipoA, equipoB));
    }

    @GetMapping("/plantilla")
    public Map<String, Object> plantilla(@RequestParam String equipo) {
        return respuesta(provider.plantilla(equipo));
    }

    @GetMapping("/fichajes")
    public Map<String, Object> fichajes(@RequestParam String equipo) {
        return respuesta(provider.fichajes(equipo));
    }

    @GetMapping("/jugador")
    public Map<String, Object> estadisticasJugador(
            @RequestParam String jugador,
            @RequestParam String competicion,
            @RequestParam(required = false) Integer temporada) {
        return respuesta(provider.estadisticasJugador(jugador, competicion, temporada));
    }

    @GetMapping("/goleadores/{competicion}")
    public Map<String, Object> goleadores(
            @PathVariable String competicion,
            @RequestParam(required = false) Integer temporada) {
        return respuesta(provider.goleadores(competicion, temporada));
    }

    @GetMapping("/equipo/{id}/partidos")
    public Map<String, Object> partidosDeEquipo(
            @PathVariable int id,
            @RequestParam(defaultValue = "true") boolean proximos,
            @RequestParam(defaultValue = "5") int limite) {
        return respuesta(provider.partidosDeEquipo(id, proximos, limite));
    }

    @GetMapping("/equipos/buscar")
    public Map<String, Object> buscarEquipo(@RequestParam String nombre) {
        return respuesta(provider.buscarEquipo(nombre));
    }

    private Map<String, Object> respuesta(Object datos) {
        return Map.of("proveedor", provider.nombre(), "datos", datos);
    }

    @ExceptionHandler(FutbolApiException.class)
    public ResponseEntity<Map<String, String>> errorDeProveedor(FutbolApiException e) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("error", e.getMessage()));
    }
}
