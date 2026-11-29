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
import org.springframework.web.bind.annotation.RestController;

/** Solo rol RESPONSABLE: ve y gestiona únicamente las PQRS asignadas a él. */
@RestController
@RequestMapping("/api/responsable")
public class ResponsableController {
    private final GestionServicio servicio;

    public ResponsableController(GestionServicio servicio) { this.servicio = servicio; }

    @GetMapping("/pqrs")
    public List<PqrsResumen> misCasos(@AuthenticationPrincipal UsuarioPrincipal u) {
        return servicio.asignadasA(u.actor());
    }

    /** Compañeros de mi misma área (a quienes puedo reasignar un caso). */
    @GetMapping("/companeros")
    public List<ResponsableResumen> companeros(@AuthenticationPrincipal UsuarioPrincipal u) {
        return servicio.companeros(u.actor());
    }

    @PostMapping("/pqrs/{radicado}/reasignar")
    public PqrsDetalle reasignar(@PathVariable("radicado") String radicado, @RequestBody ReasignarRequest req,
                                 @AuthenticationPrincipal UsuarioPrincipal u) {
        return servicio.reasignarComoResponsable(radicado, req, u.actor());
    }

    @GetMapping("/pqrs/{radicado}")
    public PqrsDetalle detalle(@PathVariable("radicado") String radicado, @AuthenticationPrincipal UsuarioPrincipal u) {
        return servicio.detalle(radicado, u.actor());
    }

    /** Body: { "estado": "EN_GESTION" }  o  { "estado": "RESPONDIDA", "respuesta": "texto..." }  o  { "estado": "CERRADA" } */
    @PostMapping("/pqrs/{radicado}/estado")
    public PqrsDetalle cambiarEstado(@PathVariable("radicado") String radicado, @RequestBody CambiarEstadoRequest req,
                                     @AuthenticationPrincipal UsuarioPrincipal u) {
        return servicio.cambiarEstado(radicado, req, u.actor());
    }

    /** Comentario interno (nunca lo ve el ciudadano). Body: { "texto": "..." } */
    @PostMapping("/pqrs/{radicado}/comentario")
    public PqrsDetalle comentar(@PathVariable("radicado") String radicado, @RequestBody ComentarioRequest req,
                                @AuthenticationPrincipal UsuarioPrincipal u) {
        return servicio.comentar(radicado, req, u.actor());
    }
}
