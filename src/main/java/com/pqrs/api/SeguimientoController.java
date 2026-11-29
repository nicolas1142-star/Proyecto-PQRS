package com.pqrs.api;

import com.pqrs.api.dto.Dtos.*;
import com.pqrs.seguridad.UsuarioPrincipal;
import com.pqrs.servicio.GestionServicio;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Solo lectura para ANALISTA, SUPERVISOR y ADMIN. Aquí colgarán después dashboard, alertas y reportes. */
@RestController
@RequestMapping("/api/seguimiento")
public class SeguimientoController {
    private final GestionServicio servicio;

    public SeguimientoController(GestionServicio servicio) { this.servicio = servicio; }

    @GetMapping("/pqrs")
    public List<PqrsResumen> listar(@RequestParam(name = "estado", required = false) String estado) {
        return servicio.listar(estado);
    }

    @GetMapping("/pqrs/{radicado}")
    public PqrsDetalle detalle(@PathVariable("radicado") String radicado, @AuthenticationPrincipal UsuarioPrincipal u) {
        return servicio.detalle(radicado, u.actor());
    }

    @GetMapping("/responsables")
    public List<ResponsableResumen> responsables(@RequestParam(name = "areaId", required = false) Long areaId) {
        return servicio.responsables(areaId);
    }

    @GetMapping("/areas")
    public List<AreaResumen> areas() { return servicio.areas(); }
}
