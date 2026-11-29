package com.pqrs.dominio;

import java.util.List;

/**
 * CSV pensado para abrir en Excel en español (separador ";", BOM UTF-8).
 * Neutraliza la "inyección de fórmulas": una celda que empiece por = + - @ se prefija con apóstrofo.
 */
public final class Csv {
    private Csv() {}

    public static String celda(String valor) {
        String v = valor == null ? "" : valor.replace("\r", " ").replace("\n", " ");
        if (!v.isEmpty() && "=+-@\t".indexOf(v.charAt(0)) >= 0) v = "'" + v;
        if (v.contains(";") || v.contains("\"")) v = "\"" + v.replace("\"", "\"\"") + "\"";
        return v;
    }

    public static String fila(List<String> valores) {
        return String.join(";", valores.stream().map(Csv::celda).toList());
    }

    /** Texto completo con BOM al inicio. */
    public static String documento(List<String> encabezado, List<List<String>> filas) {
        StringBuilder sb = new StringBuilder("\uFEFF").append(fila(encabezado)).append("\r\n");
        for (List<String> f : filas) sb.append(fila(f)).append("\r\n");
        return sb.toString();
    }
}
