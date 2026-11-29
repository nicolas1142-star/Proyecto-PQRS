package com.pqrs.servicio;

import com.pqrs.api.dto.Dtos.AlertaDto;
import com.pqrs.dominio.Estado;
import com.pqrs.dominio.NoEncontradoException;
import com.pqrs.dominio.SlaCalculator;
import com.pqrs.dominio.SlaCalculator.Semaforo;
import com.pqrs.dominio.TipoAlerta;
import com.pqrs.modelo.Alerta;
import com.pqrs.modelo.Pqrs;
import com.pqrs.repositorio.AlertaRepository;
import com.pqrs.repositorio.PqrsRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** RF-11 / HU-06: alertas automáticas de casos próximos a vencer o vencidos. */
@Service
public class AlertaServicio {
    private final PqrsRepository pqrsRepo;
    private final AlertaRepository alertaRepo;
    private final SlaServicio sla;
    private final Clock clock;

    public AlertaServicio(PqrsRepository pqrsRepo, AlertaRepository alertaRepo, SlaServicio sla, Clock clock) {
        this.pqrsRepo = pqrsRepo;
        this.alertaRepo = alertaRepo;
        this.sla = sla;
        this.clock = clock;
    }

    /** Revisa los casos abiertos y crea las alertas que falten. Es idempotente. @return alertas nuevas */
    @Transactional
    public int generar() {
        LocalDate hoy = LocalDate.now(clock);
        Set<LocalDate> festivos = sla.festivos();
        int nuevas = 0;
        for (Pqrs p : pqrsRepo.findByEstadoIn(List.of(Estado.ASIGNADA, Estado.EN_GESTION))) {
            Semaforo s = sla.semaforo(p, hoy, festivos);
            if (s == null || s == Semaforo.EN_TIEMPO) continue;
            TipoAlerta tipo = s == Semaforo.VENCIDO ? TipoAlerta.VENCIDA : TipoAlerta.PROXIMO_A_VENCER;
            if (!alertaRepo.existsByPqrsIdAndTipo(p.getId(), tipo)) {
                alertaRepo.save(new Alerta(p.getId(), tipo, LocalDateTime.now(clock)));
                nuevas++;
            }
        }
        return nuevas;
    }

    @Transactional(readOnly = true)
    public List<AlertaDto> listar() {
        List<Alerta> alertas = alertaRepo.findAllByOrderByVistaAscCreadaEnDesc();
        Map<Long, Pqrs> casos = pqrsRepo.findAllById(alertas.stream().map(Alerta::getPqrsId).toList()).stream()
            .collect(Collectors.toMap(Pqrs::getId, Function.identity()));
        LocalDate hoy = LocalDate.now(clock);
        Set<LocalDate> festivos = sla.festivos();

        return alertas.stream().map(a -> {
            Pqrs p = casos.get(a.getPqrsId());
            int retraso = p.getFechaLimite() == null ? 0 : SlaCalculator.diasRetraso(hoy, p.getFechaLimite(), festivos);
            return new AlertaDto(a.getId(), p.getRadicado(), a.getTipo().etiqueta(), p.getEstado().etiqueta(),
                p.getPrioridad() == null ? null : p.getPrioridad().etiqueta(),
                p.getArea() == null ? null : p.getArea().getNombre(),
                p.getResponsable() == null ? null : p.getResponsable().getNombre(),
                p.getFechaLimite(), retraso, a.getCreadaEn(), a.isVista());
        }).toList();
    }

    @Transactional
    public void marcarVista(Long id) {
        Alerta a = alertaRepo.findById(id).orElseThrow(() -> new NoEncontradoException("No existe la alerta."));
        a.marcarVista();
        alertaRepo.save(a);
    }
}
