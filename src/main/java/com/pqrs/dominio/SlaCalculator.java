package com.pqrs.dominio;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

/** Plazos en días HÁBILES (lunes a viernes, excluyendo festivos). Sin dependencias de Spring. */
public final class SlaCalculator {
    private SlaCalculator() {}

    public enum Semaforo {
        EN_TIEMPO("En tiempo"), PROXIMO_A_VENCER("Próximo a vencer"), VENCIDO("Vencido");
        private final String etiqueta;
        Semaforo(String e) { etiqueta = e; }
        public String etiqueta() { return etiqueta; }
    }

    public static boolean esHabil(LocalDate f, Set<LocalDate> festivos) {
        DayOfWeek d = f.getDayOfWeek();
        return d != DayOfWeek.SATURDAY && d != DayOfWeek.SUNDAY && !festivos.contains(f);
    }

    /** El día de partida no cuenta: 5 días hábiles desde un lunes vence el lunes siguiente. */
    public static LocalDate sumarDiasHabiles(LocalDate desde, int dias, Set<LocalDate> festivos) {
        if (dias < 0) throw new IllegalArgumentException("Los días no pueden ser negativos.");
        LocalDate f = desde;
        int contados = 0;
        while (contados < dias) {
            f = f.plusDays(1);
            if (esHabil(f, festivos)) contados++;
        }
        return f;
    }

    /** Días hábiles d tales que desde < d <= hasta. */
    public static int diasHabilesEntre(LocalDate desde, LocalDate hasta, Set<LocalDate> festivos) {
        int n = 0;
        for (LocalDate d = desde.plusDays(1); !d.isAfter(hasta); d = d.plusDays(1)) {
            if (esHabil(d, festivos)) n++;
        }
        return n;
    }

    /** VENCIDO si hoy es posterior a la fecha límite; PRÓXIMO si quedan <= umbral días hábiles. */
    public static Semaforo semaforo(LocalDate hoy, LocalDate fechaLimite, Set<LocalDate> festivos, int umbralDias) {
        if (hoy.isAfter(fechaLimite)) return Semaforo.VENCIDO;
        return diasHabilesEntre(hoy, fechaLimite, festivos) <= umbralDias ? Semaforo.PROXIMO_A_VENCER : Semaforo.EN_TIEMPO;
    }

    /** Días hábiles de retraso (0 si no está vencido). Lo usará la alerta al supervisor. */
    public static int diasRetraso(LocalDate hoy, LocalDate fechaLimite, Set<LocalDate> festivos) {
        return hoy.isAfter(fechaLimite) ? diasHabilesEntre(fechaLimite, hoy, festivos) : 0;
    }
}
