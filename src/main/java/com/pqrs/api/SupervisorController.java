package com.pqrs.api;

import com.pqrs.api.dto.Dtos.AlertaDto;
import com.pqrs.api.dto.Dtos.Dashboard;
import com.pqrs.api.dto.Dtos.FilaReporte;
import com.pqrs.dominio.ValidacionException;
import com.pqrs.servicio.AdminServicio;
import com.pqrs.servicio.AlertaServicio;
import com.pqrs.servicio.ReporteServicio;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** SUPERVISOR y ADMIN: alertas, dashboard y reportes (solo lectura sobre los casos). */
@RestController
@RequestMapping("/api/supervisor")
public class SupervisorController {
    private final AlertaServicio alertas;
    private final ReporteServicio reportes;
    private final Clock clock;

    public SupervisorController(AlertaServicio alertas, ReporteServicio reportes, Clock clock) {
        this.alertas = alertas;
        this.reportes = reportes;
        this.clock = clock;
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard() { return reportes.dashboard(); }

    @GetMapping("/alertas")
    public List<AlertaDto> alertas() { return alertas.listar(); }

    @PostMapping("/alertas/{id}/vista")
    public ResponseEntity<Void> marcarVista(@PathVariable("id") Long id) {
        alertas.marcarVista(id);
        return ResponseEntity.noContent().build();
    }

    /** Fuerza la revisión sin esperar a la tarea horaria (útil en demostraciones). */
    @PostMapping("/alertas/recalcular")
    public Map<String, Integer> recalcular() { return Map.of("nuevas", alertas.generar()); }

    @GetMapping("/reporte")
    public List<FilaReporte> reporte(@RequestParam(name = "desde", required = false) String desde,
                                     @RequestParam(name = "hasta", required = false) String hasta,
                                     @RequestParam(name = "estado", required = false) String estado,
                                     @RequestParam(name = "tipo", required = false) String tipo,
                                     @RequestParam(name = "areaId", required = false) Long areaId,
                                     @RequestParam(name = "responsableId", required = false) Long responsableId) {
        return reportes.reporte(fecha("desde", desde), fecha("hasta", hasta), estado, tipo, areaId, responsableId);
    }

    @GetMapping("/reporte.csv")
    public ResponseEntity<byte[]> reporteCsv(@RequestParam(name = "desde", required = false) String desde,
                                             @RequestParam(name = "hasta", required = false) String hasta,
                                             @RequestParam(name = "estado", required = false) String estado,
                                             @RequestParam(name = "tipo", required = false) String tipo,
                                             @RequestParam(name = "areaId", required = false) Long areaId,
                                             @RequestParam(name = "responsableId", required = false) Long responsableId) {
        String csv = reportes.aCsv(reportes.reporte(fecha("desde", desde), fecha("hasta", hasta), estado, tipo, areaId, responsableId));
        return descarga(csv.getBytes(StandardCharsets.UTF_8), new MediaType("text", "csv", StandardCharsets.UTF_8), "csv");
    }

    @GetMapping("/reporte.xlsx")
    public ResponseEntity<byte[]> reporteExcel(@RequestParam(name = "desde", required = false) String desde,
                                               @RequestParam(name = "hasta", required = false) String hasta,
                                               @RequestParam(name = "estado", required = false) String estado,
                                               @RequestParam(name = "tipo", required = false) String tipo,
                                               @RequestParam(name = "areaId", required = false) Long areaId,
                                               @RequestParam(name = "responsableId", required = false) Long responsableId) {
        byte[] xlsx = reportes.aExcel(reportes.reporte(fecha("desde", desde), fecha("hasta", hasta), estado, tipo, areaId, responsableId));
        return descarga(xlsx, MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"), "xlsx");
    }

    private ResponseEntity<byte[]> descarga(byte[] contenido, MediaType tipo, String extension) {
        return ResponseEntity.ok()
            .contentType(tipo)
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("reporte-pqrs-" + LocalDate.now(clock) + "." + extension).build().toString())
            .header("X-Content-Type-Options", "nosniff")
            .body(contenido);
    }

    private static LocalDate fecha(String campo, String valor) {
        if (valor == null || valor.isBlank()) return null;
        try {
            return AdminServicio.parsearFecha(valor);
        } catch (ValidacionException e) {
            throw new ValidacionException(campo, "Fecha no válida (use AAAA-MM-DD).");
        }
    }
}
