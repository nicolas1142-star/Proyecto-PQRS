package com.pqrs.dominio;

import java.text.Normalizer;
import java.util.Locale;

/** Utilidad interna: compara textos sin importar tildes ni mayúsculas. */
final class Texto {
    private Texto() {}

    static String normalizar(String s) {
        if (s == null) return "";
        String sinTildes = Normalizer.normalize(s.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinTildes.toLowerCase(Locale.ROOT);
    }
}
