package com.futbot.futbol;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

// Relaciona lo que escribe el usuario ("Barça", "Atleti", "PSG") con el nombre del proveedor
public final class NombresEquipo {

    // Palabras genéricas que no distinguen a un equipo
    private static final Set<String> RELLENO = Set.of(
            "real", "club", "cf", "fc", "cd", "ud", "sd", "rc", "ac", "sc", "de", "del", "la", "the", "deportivo");
    private static final int PREFIJO_MINIMO = 4;
    private static final double PARECIDO_MINIMO = 0.5;

    private NombresEquipo() {
    }

    // 1 = mismo equipo, 0 = nada en común
    public static double parecido(String buscado, String nombre) {
        String b = limpiar(buscado);
        String n = limpiar(nombre);
        if (b.isEmpty() || n.isEmpty()) {
            return 0;
        }
        if (b.equals(n) || b.equals(iniciales(n))) {
            return 1;
        }
        List<String> palabrasB = distintivas(b);
        List<String> palabrasN = new ArrayList<>(distintivas(n));
        int total = palabrasB.size() + palabrasN.size();
        int comunes = 0;
        for (String palabra : palabrasB) {
            if (palabrasN.removeIf(otra -> coinciden(palabra, otra))) {
                comunes++;
            }
        }
        return 0.99 * 2 * comunes / total;
    }

    // El elemento cuyo nombre más se parece; vacío si ninguno se parece o si hay empate
    public static <T> List<T> mejores(String buscado, List<T> opciones, Function<T, Double> puntaje) {
        double mejor = opciones.stream().mapToDouble(puntaje::apply).max().orElse(0);
        return mejor < PARECIDO_MINIMO ? List.of() : opciones.stream().filter(o -> puntaje.apply(o) == mejor).toList();
    }

    // Minúsculas, sin acentos ni signos: API-Football rechaza las búsquedas con otros caracteres
    public static String limpiar(String texto) {
        return FootballDataProvider.normalizar(texto).replaceAll("[^a-z0-9]+", " ").strip();
    }

    private static List<String> distintivas(String limpio) {
        List<String> palabras = List.of(limpio.split(" "));
        List<String> utiles = palabras.stream().filter(p -> !RELLENO.contains(p)).toList();
        return utiles.isEmpty() ? palabras : utiles;
    }

    private static boolean coinciden(String a, String b) {
        String corta = a.length() <= b.length() ? a : b;
        String larga = corta.equals(a) ? b : a;
        if (corta.length() < PREFIJO_MINIMO) {
            return corta.length() == 3 ? larga.startsWith(corta) : larga.equals(corta);
        }
        return larga.startsWith(corta.substring(0, PREFIJO_MINIMO));
    }

    private static String iniciales(String limpio) {
        StringBuilder letras = new StringBuilder();
        for (String palabra : limpio.split(" ")) {
            letras.append(palabra.charAt(0));
        }
        return letras.toString();
    }
}
