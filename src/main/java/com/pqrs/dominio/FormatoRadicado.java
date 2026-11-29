package com.pqrs.dominio;

import java.util.Locale;
import java.util.regex.Pattern;

/** PQRS-AAAA-NNNNNN (igual que el prototipo de frontend). */
public final class FormatoRadicado {
    private FormatoRadicado() {}

    private static final Pattern VALIDO = Pattern.compile("^PQRS-\\d{4}-\\d{6}$");

    public static String formatear(int anio, int consecutivo) {
        return String.format(Locale.ROOT, "PQRS-%04d-%06d", anio, consecutivo);
    }

    public static String normalizar(String valor) {
        return valor == null ? "" : valor.trim().toUpperCase(Locale.ROOT);
    }

    public static boolean esValido(String normalizado) {
        return normalizado != null && VALIDO.matcher(normalizado).matches();
    }
}
