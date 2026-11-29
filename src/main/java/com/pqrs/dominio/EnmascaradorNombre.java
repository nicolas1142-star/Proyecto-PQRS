package com.pqrs.dominio;

/** "Juan Pérez Gómez" → "Juan P**** G****" (la consulta pública no revela el nombre completo). */
public final class EnmascaradorNombre {
    private EnmascaradorNombre() {}

    public static String enmascarar(String nombre) {
        if (nombre == null || nombre.isBlank()) return "";
        String[] partes = nombre.trim().split("\\s+");
        if (partes.length == 1) {
            String p = partes[0];
            return p.substring(0, Math.min(2, p.length())) + "****";
        }
        StringBuilder sb = new StringBuilder(partes[0]);
        for (int i = 1; i < partes.length; i++) sb.append(' ').append(partes[i].charAt(0)).append("****");
        return sb.toString();
    }
}
