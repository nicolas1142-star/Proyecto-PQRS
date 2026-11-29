package com.pqrs.api;

import com.pqrs.api.dto.Dtos.*;
import com.pqrs.seguridad.UsuarioPrincipal;
import com.pqrs.servicio.GestionServicio;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Solo rol ANALISTA (lo exige SeguridadConfig y además lo vuelve a comprobar la máquina de estados). */
@RestController
@RequestMapping("/api/analista")
public class AnalistaController {
    private final GestionServicio servicio;

    public AnalistaController(GestionServicio servicio) { this.servicio = servicio; }

    @GetMapping("/pendientes")
    public List<PqrsResumen> pendientes() { return servicio.pendientesDeValidacion(); }

    @GetMapping("/responsables")
    public List<ResponsableResumen> responsables(@RequestParam(name = "areaId", required = false) Long areaId) {
        return servicio.responsables(areaId);
    }

    @PostMapping("/pqrs/{radicado}/validar")
    public PqrsDetalle validar(@PathVariable("radicado") String radicado, @RequestBody ValidarRequest req,
                               @AuthenticationPrincipal UsuarioPrincipal u) {
        return servicio.validar(radicado, req, u.actor());
    }

    @PostMapping("/pqrs/{radicado}/rechazar")
    public PqrsDetalle rechazar(@PathVariable("radicado") String radicado, @RequestBody RechazarRequest req,
                                @AuthenticationPrincipal UsuarioPrincipal u) {
        return servicio.rechazar(radicado, req, u.actor());
    }

    @PostMapping("/pqrs/{radicado}/asignar")
    public PqrsDetalle asignar(@PathVariable("radicado") String radicado, @RequestBody AsignarRequest req,
                               @AuthenticationPrincipal UsuarioPrincipal u) {
        return servicio.asignar(radicado, req, u.actor());
    }

    /** Comentario interno (nunca lo ve el ciudadano). Body: { "texto": "..." } */
    @PostMapping("/pqrs/{radicado}/comentario")
    public PqrsDetalle comentar(@PathVariable("radicado") String radicado, @RequestBody ComentarioRequest req,
                                @AuthenticationPrincipal UsuarioPrincipal u) {
        return servicio.comentar(radicado, req, u.actor());
    }
}
