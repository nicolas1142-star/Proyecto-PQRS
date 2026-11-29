package com.pqrs.servicio;

import com.pqrs.api.dto.Dtos.Conteo;
import com.pqrs.api.dto.Dtos.Dashboard;
import com.pqrs.api.dto.Dtos.FilaReporte;
import com.pqrs.dominio.CumplimientoSla;
import com.pqrs.dominio.CumplimientoSla.Evaluacion;
import com.pqrs.dominio.CumplimientoSla.Resultado;
import com.pqrs.dominio.Csv;
import com.pqrs.dominio.Estado;
import com.pqrs.dominio.ExcelSimple;
import com.pqrs.dominio.SlaCalculator;
import com.pqrs.dominio.SlaCalculator.Semaforo;
import com.pqrs.dominio.TipoPqrs;
import com.pqrs.dominio.ValidacionException;
import com.pqrs.modelo.Pqrs;
import com.pqrs.modelo.Respuesta;
import com.pqrs.repositorio.AlertaRepository;
import com.pqrs.repositorio.PqrsRepository;
import com.pqrs.repositorio.RespuestaRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dashboard y reportes (RF-15, RF-16, RF-18). Calcula en memoria: suficiente para el volumen de un
 * prototipo. Con muchos miles de casos conviene pasarlo a consultas SQL agregadas.
 */
@Service
public class ReporteServicio {
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter SOLO_FECHA = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final PqrsRepository pqrsRepo;
    private final RespuestaRepository respuestaRepo;
    private final AlertaRepository alertaRepo;
    private final SlaServicio sla;
    private final Clock clock;

    public ReporteServicio(PqrsRepository pqrsRepo, RespuestaRepository respuestaRepo, AlertaRepository alertaRepo,
                           SlaServicio sla, Clock clock) {
        this.pqrsRepo = pqrsRepo;
        this.respuestaRepo = respuestaRepo;
        this.alertaRepo = alertaRepo;
        this.sla = sla;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Dashboard dashboard() {
        List<Pqrs> todas = pqrsRepo.findAll();
        Map<Long, LocalDateTime> respuestas = primerasRespuestas();
        LocalDate hoy = LocalDate.now(clock);
        Set<LocalDate> festivos = sla.festivos();

        Map<String, Long> porEstado = new LinkedHashMap<>();
        for (Estado e : Estado.values()) porEstado.put(e.etiqueta(), 0L);
        Map<String, Long> porTipo = new LinkedHashMap<>();
        for (TipoPqrs t : TipoPqrs.values()) porTipo.put(t.etiqueta(), 0L);
        Map<String, Long> porArea = new LinkedHashMap<>();

        long abiertas = 0, enTiempo = 0, proximas = 0, vencidas = 0, cumplidas = 0, incumplidas = 0;
        long sumaDiasRespuesta = 0, conRespuesta = 0;
        for (Pqrs p : todas) {
            porEstado.merge(p.getEstado().etiqueta(), 1L, Long::sum);
            porTipo.merge(tipoEfectivo(p).etiqueta(), 1L, Long::sum);
            porArea.merge(p.getArea() == null ? "Sin asignar" : p.getArea().getNombre(), 1L, Long::sum);

            Semaforo s = sla.semaforo(p, hoy, festivos);
            if (s != null) {
                abiertas++;
                if (s == Semaforo.EN_TIEMPO) enTiempo++;
                else if (s == Semaforo.PROXIMO_A_VENCER) proximas++;
                else vencidas++;
            }
            LocalDateTime primeraRespuesta = respuestas.get(p.getId());
            if (primeraRespuesta != null && p.getEstado() != Estado.RECHAZADA) {   // un rechazo no es una respuesta de fondo
                sumaDiasRespuesta += SlaCalculator.diasHabilesEntre(p.getFechaRadicacion().toLocalDate(), primeraRespuesta.toLocalDate(), festivos);
                conRespuesta++;
            }
            Resultado r = evaluar(p, respuestas, hoy, festivos).resultado();
            if (r == Resultado.CUMPLIDO) cumplidas++;
            else if (r == Resultado.INCUMPLIDO) incumplidas++;
        }
        long base = cumplidas + incumplidas;
        Double pct = base == 0 ? null : Math.round(cumplidas * 1000.0 / base) / 10.0;

        Double promedio = conRespuesta == 0 ? null : Math.round(sumaDiasRespuesta * 10.0 / conRespuesta) / 10.0;

        return new Dashboard(todas.size(), abiertas, enTiempo, proximas, vencidas, cumplidas, incumplidas, pct, promedio,
            alertaRepo.countByVistaFalse(), conteos(porEstado), conteos(porTipo), conteos(porArea));
    }

    @Transactional(readOnly = true)
    public List<FilaReporte> reporte(LocalDate desde, LocalDate hasta, String estado, String tipo, Long areaId, Long responsableId) {
        Estado estadoFiltro = null;
        if (estado != null && !estado.isBlank())
            estadoFiltro = Estado.parsear(estado).orElseThrow(() -> new ValidacionException("estado", "Estado no válido."));
        TipoPqrs tipoFiltro = null;
        if (tipo != null && !tipo.isBlank())
            tipoFiltro = TipoPqrs.parsear(tipo).orElseThrow(() -> new ValidacionException("tipo", "Tipo no válido."));
        if (desde != null && hasta != null && desde.isAfter(hasta))
            throw new ValidacionException("desde", "La fecha inicial no puede ser posterior a la final.");

        Map<Long, LocalDateTime> respuestas = primerasRespuestas();
        LocalDate hoy = LocalDate.now(clock);
        Set<LocalDate> festivos = sla.festivos();
        List<FilaReporte> filas = new ArrayList<>();

        for (Pqrs p : pqrsRepo.findAll()) {
            LocalDate fecha = p.getFechaRadicacion().toLocalDate();
            if (desde != null && fecha.isBefore(desde)) continue;
            if (hasta != null && fecha.isAfter(hasta)) continue;
            if (estadoFiltro != null && p.getEstado() != estadoFiltro) continue;
            if (tipoFiltro != null && tipoEfectivo(p) != tipoFiltro) continue;
            if (areaId != null && (p.getArea() == null || !areaId.equals(p.getArea().getId()))) continue;
            if (responsableId != null && (p.getResponsable() == null || !responsableId.equals(p.getResponsable().getId()))) continue;

            Evaluacion ev = evaluar(p, respuestas, hoy, festivos);
            filas.add(new FilaReporte(p.getRadicado(), tipoEfectivo(p).etiqueta(), p.getEstado().etiqueta(),
                p.getArea() == null ? "" : p.getArea().getNombre(),
                p.getResponsable() == null ? "" : p.getResponsable().getNombre(),
                p.getPrioridad() == null ? "" : p.getPrioridad().etiqueta(),
                p.getFechaRadicacion(), p.getFechaLimite(), respuestas.get(p.getId()),
                ev.resultado().etiqueta(), ev.diasRetraso()));
        }
        filas.sort(Comparator.comparing(FilaReporte::fechaRadicacion));
        return filas;
    }

    private static final List<String> ENCABEZADO = List.of("Radicado", "Tipo", "Estado", "Área", "Responsable", "Prioridad",
        "Fecha radicación", "Fecha límite", "Fecha respuesta", "Cumplimiento SLA", "Días hábiles de retraso");

    private static List<List<Object>> celdas(List<FilaReporte> filas) {
        List<List<Object>> datos = new ArrayList<>();
        for (FilaReporte f : filas) {
            datos.add(List.of(f.radicado(), f.tipo(), f.estado(), f.area(), f.responsable(), f.prioridad(),
                f.fechaRadicacion().format(FECHA_HORA),
                f.fechaLimite() == null ? "" : f.fechaLimite().format(SOLO_FECHA),
                f.fechaRespuesta() == null ? "" : f.fechaRespuesta().format(FECHA_HORA),
                f.cumplimiento(), f.diasRetraso()));
        }
        return datos;
    }

    /** CSV (separador ";", BOM UTF-8 y protección contra fórmulas; ver Csv). */
    public String aCsv(List<FilaReporte> filas) {
        return Csv.documento(ENCABEZADO, celdas(filas).stream()
            .map(f -> f.stream().map(String::valueOf).toList()).toList());
    }

    /** Libro de Excel (.xlsx) real, generado sin librerías externas (ver ExcelSimple). */
    public byte[] aExcel(List<FilaReporte> filas) {
        return ExcelSimple.generar("Reporte PQRS", ENCABEZADO, celdas(filas));
    }

    // ---------- internos ----------

    private Map<Long, LocalDateTime> primerasRespuestas() {
        Map<Long, LocalDateTime> m = new java.util.HashMap<>();
        for (Respuesta r : respuestaRepo.findAll()) m.merge(r.getPqrsId(), r.getCreadaEn(), (a, b) -> a.isBefore(b) ? a : b);
        return m;
    }

    private Evaluacion evaluar(Pqrs p, Map<Long, LocalDateTime> respuestas, LocalDate hoy, Set<LocalDate> festivos) {
        LocalDateTime r = respuestas.get(p.getId());
        return CumplimientoSla.evaluar(p.getEstado(), p.getFechaLimite(), r == null ? null : r.toLocalDate(), hoy, festivos);
    }

    private static TipoPqrs tipoEfectivo(Pqrs p) {
        return p.getTipoClasificado() != null ? p.getTipoClasificado() : p.getTipoOriginal();
    }

    private static List<Conteo> conteos(Map<String, Long> m) {
        return m.entrySet().stream().map(e -> new Conteo(e.getKey(), e.getValue())).toList();
    }
}
