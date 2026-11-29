package com.pqrs.dominio;

import java.time.LocalDate;
import java.util.Set;

/** ¿Se respondió dentro del plazo? Base de los reportes de cumplimiento (RF-16). */
public final class CumplimientoSla {
    private CumplimientoSla() {}

    public enum Resultado {
        CUMPLIDO("Cumplido"), INCUMPLIDO("Incumplido"), EN_CURSO("En curso"), NO_APLICA("No aplica");
        private final String etiqueta;
        Resultado(String e) { etiqueta = e; }
        public String etiqueta() { return etiqueta; }
    }

    public record Evaluacion(Resultado resultado, int diasRetraso) {}

    /**
     * @param fechaPrimeraRespuesta día en que se registró la respuesta (null si aún no hay)
     */
    public static Evaluacion evaluar(Estado estado, LocalDate fechaLimite, LocalDate fechaPrimeraRespuesta,
                                     LocalDate hoy, Set<LocalDate> festivos) {
        if (estado == Estado.RECHAZADA || fechaLimite == null) return new Evaluacion(Resultado.NO_APLICA, 0);
        if (fechaPrimeraRespuesta != null) {
            if (!fechaPrimeraRespuesta.isAfter(fechaLimite)) return new Evaluacion(Resultado.CUMPLIDO, 0);
            return new Evaluacion(Resultado.INCUMPLIDO, SlaCalculator.diasHabilesEntre(fechaLimite, fechaPrimeraRespuesta, festivos));
        }
        if (hoy.isAfter(fechaLimite)) return new Evaluacion(Resultado.INCUMPLIDO, SlaCalculator.diasRetraso(hoy, fechaLimite, festivos));
        return new Evaluacion(Resultado.EN_CURSO, 0);
    }
}
