package com.pqrs.dominio;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Port de validators.js al servidor: el cliente puede evadirse, esto no. */
public final class ValidadorSolicitud {
    private ValidadorSolicitud() {}

    public static final int MIN_DESCRIPCION = 20;
    public static final int MAX_DESCRIPCION = 5000;
    public static final int MAX_TEXTO_CORTO = 150;
    private static final Pattern EMAIL = Pattern.compile("^\\S+@\\S+\\.\\S+$");

    public static boolean emailValido(String email) {
        return email != null && email.length() <= MAX_TEXTO_CORTO && EMAIL.matcher(email.trim()).matches();
    }

    /** Validación al radicar (campo → mensaje). Vacío = todo bien. */
    public static Map<String, String> validar(String tipo, String nombre, String email, String descripcion) {
        Map<String, String> e = new LinkedHashMap<>();
        if (TipoPqrs.parsear(tipo).isEmpty()) e.put("tipo", "Selecciona un tipo válido.");
        if (nombre == null || nombre.isBlank()) e.put("nombre", "El nombre es obligatorio.");
        else if (nombre.trim().length() > MAX_TEXTO_CORTO) e.put("nombre", "El nombre es demasiado largo.");
        if (!emailValido(email)) e.put("email", "Correo no válido.");
        String d = descripcion == null ? "" : descripcion.trim();
        if (d.length() < MIN_DESCRIPCION) e.put("descripcion", "Describe tu solicitud (mínimo " + MIN_DESCRIPCION + " caracteres).");
        else if (d.length() > MAX_DESCRIPCION) e.put("descripcion", "La descripción es demasiado larga (máximo " + MAX_DESCRIPCION + ").");
        return e;
    }

    /** Datos obligatorios que el analista comprueba ("información mínima"). */
    public static List<String> faltantes(String nombre, String email, String descripcion, int numAdjuntos) {
        List<String> f = new ArrayList<>();
        if (nombre == null || nombre.isBlank()) f.add("Nombre");
        if (!emailValido(email)) f.add("Correo electrónico válido");
        if (descripcion == null || descripcion.trim().length() < MIN_DESCRIPCION) f.add("Descripción (mínimo " + MIN_DESCRIPCION + " caracteres)");
        if (numAdjuntos < 1) f.add("Evidencia adjunta");
        return f;
    }
}
