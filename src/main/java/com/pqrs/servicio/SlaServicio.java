package com.pqrs.servicio;

import com.pqrs.dominio.Prioridad;
import com.pqrs.dominio.ReglaNegocioException;
import com.pqrs.dominio.SlaCalculator;
import com.pqrs.dominio.SlaCalculator.Semaforo;
import com.pqrs.dominio.TipoPqrs;
import com.pqrs.modelo.ConfigSla;
import com.pqrs.modelo.Festivo;
import com.pqrs.modelo.Pqrs;
import com.pqrs.repositorio.ConfigSlaRepository;
import com.pqrs.repositorio.FestivoRepository;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SlaServicio {
    private final ConfigSlaRepository slaRepo;
    private final FestivoRepository festivoRepo;
    private final int umbralProximoDias;

    public SlaServicio(ConfigSlaRepository slaRepo, FestivoRepository festivoRepo,
                       @Value("${pqrs.sla.umbral-proximo-dias:2}") int umbralProximoDias) {
        this.slaRepo = slaRepo;
        this.festivoRepo = festivoRepo;
        this.umbralProximoDias = umbralProximoDias;
    }

    @Transactional(readOnly = true)
    public Set<LocalDate> festivos() {
        return festivoRepo.findAll().stream().filter(Festivo::isActivo).map(Festivo::getFecha).collect(Collectors.toSet());
    }

    /**
     * Fecha límite = desde + días hábiles configurados para (tipo, prioridad).
     * DECISIÓN A CONFIRMAR: el plazo se cuenta desde la RADICACIÓN (así corre el plazo legal),
     * no desde la asignación como hacía el prototipo.
     */
    @Transactional(readOnly = true)
    public LocalDate calcularFechaLimite(TipoPqrs tipo, Prioridad prioridad, LocalDate desde) {
        int dias = slaRepo.findByTipoAndPrioridad(tipo, prioridad)
            .map(ConfigSla::getDiasHabiles)
            .orElseThrow(() -> new ReglaNegocioException(
                "No hay un plazo configurado para " + tipo.etiqueta() + " con prioridad " + prioridad.etiqueta() + "."));
        return SlaCalculator.sumarDiasHabiles(desde, dias, festivos());
    }

    /** Semáforo de un caso; null si el caso ya no corre contra el plazo (respondido, cerrado, rechazado). */
    public Semaforo semaforo(Pqrs p, LocalDate hoy, Set<LocalDate> festivos) {
        if (!p.getEstado().correPlazo() || p.getFechaLimite() == null) return null;
        return SlaCalculator.semaforo(hoy, p.getFechaLimite(), festivos, umbralProximoDias);
    }
}
