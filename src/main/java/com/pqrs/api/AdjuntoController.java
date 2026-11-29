package com.pqrs.api;

import com.pqrs.seguridad.UsuarioPrincipal;
import com.pqrs.servicio.GestionServicio;
import com.pqrs.servicio.GestionServicio.Archivo;
import java.nio.charset.StandardCharsets;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/adjuntos")
public class AdjuntoController {
    private final GestionServicio servicio;

    public AdjuntoController(GestionServicio servicio) { this.servicio = servicio; }

    /** Descifra al vuelo; requiere sesión y deja rastro en el historial. */
    @GetMapping("/{id}")
    public ResponseEntity<byte[]> descargar(@PathVariable("id") Long id, @AuthenticationPrincipal UsuarioPrincipal u) {
        Archivo a = servicio.descargarAdjunto(id, u.actor());
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(a.tipoMime()))
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(a.nombre(), StandardCharsets.UTF_8).build().toString())
            .header("X-Content-Type-Options", "nosniff")
            .body(a.contenido());
    }
}
