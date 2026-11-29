package com.pqrs.api;

import com.pqrs.api.dto.Dtos.ConsultaPublicaResponse;
import com.pqrs.api.dto.Dtos.RadicarResponse;
import com.pqrs.servicio.RadicacionServicio;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Endpoints SIN sesión: radicar y consultar. No existe PUT ni DELETE sobre una PQRS. */
@RestController
@RequestMapping("/api/publico")
public class PublicoController {
    private final RadicacionServicio servicio;

    public PublicoController(RadicacionServicio servicio) { this.servicio = servicio; }

    @PostMapping(value = "/pqrs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<RadicarResponse> radicar(
        @RequestParam(name = "tipo", required = false) String tipo,
        @RequestParam(name = "nombre", required = false) String nombre,
        @RequestParam(name = "email", required = false) String email,
        @RequestParam(name = "descripcion", required = false) String descripcion,
        @RequestParam(name = "autorizacion", required = false) String autorizacion,
        @RequestParam(name = "evidencia", required = false) List<MultipartFile> evidencia) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(servicio.radicar(tipo, nombre, email, descripcion, "true".equalsIgnoreCase(autorizacion) || "on".equalsIgnoreCase(autorizacion), evidencia));
    }

    @GetMapping("/pqrs/{radicado}")
    public ConsultaPublicaResponse consultar(@PathVariable("radicado") String radicado) {
        return servicio.consultar(radicado);
    }
}
