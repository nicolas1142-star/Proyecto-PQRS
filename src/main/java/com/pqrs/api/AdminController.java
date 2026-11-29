package com.pqrs.api;

import com.pqrs.api.dto.Dtos.*;
import com.pqrs.seguridad.UsuarioPrincipal;
import com.pqrs.servicio.AdminServicio;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Solo ADMIN. Nada se elimina: usuarios, áreas y festivos se desactivan. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminServicio servicio;

    public AdminController(AdminServicio servicio) { this.servicio = servicio; }

    // ---- usuarios ----
    @GetMapping("/usuarios")
    public List<UsuarioAdmin> usuarios() { return servicio.usuarios(); }

    @PostMapping("/usuarios")
    public ResponseEntity<UsuarioAdmin> crearUsuario(@RequestBody CrearUsuarioRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(servicio.crearUsuario(req));
    }

    @PutMapping("/usuarios/{id}")
    public UsuarioAdmin actualizarUsuario(@PathVariable("id") Long id, @RequestBody ActualizarUsuarioRequest req,
                                          @AuthenticationPrincipal UsuarioPrincipal u) {
        return servicio.actualizarUsuario(id, req, u.actor());
    }

    @PostMapping("/usuarios/{id}/clave")
    public ResponseEntity<Void> restablecerClave(@PathVariable("id") Long id, @RequestBody ClaveRequest req) {
        servicio.restablecerClave(id, req);
        return ResponseEntity.noContent().build();
    }

    // ---- áreas ----
    @GetMapping("/areas")
    public List<AreaAdmin> areas() { return servicio.areas(); }

    @PostMapping("/areas")
    public ResponseEntity<AreaAdmin> crearArea(@RequestBody AreaRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(servicio.crearArea(req));
    }

    @PutMapping("/areas/{id}")
    public AreaAdmin actualizarArea(@PathVariable("id") Long id, @RequestBody AreaRequest req) {
        return servicio.actualizarArea(id, req);
    }

    // ---- plazos ----
    @GetMapping("/sla")
    public List<SlaItem> sla() { return servicio.sla(); }

    @PutMapping("/sla/{id}")
    public SlaItem actualizarSla(@PathVariable("id") Long id, @RequestBody SlaRequest req) {
        return servicio.actualizarSla(id, req);
    }

    // ---- festivos ----
    @GetMapping("/festivos")
    public List<FestivoItem> festivos() { return servicio.festivos(); }

    @PostMapping("/festivos")
    public ResponseEntity<FestivoItem> agregarFestivo(@RequestBody FestivoRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(servicio.agregarFestivo(req));
    }

    @PutMapping("/festivos/{fecha}")
    public FestivoItem cambiarFestivo(@PathVariable("fecha") String fecha, @RequestBody FestivoRequest req) {
        return servicio.cambiarFestivo(AdminServicio.parsearFecha(fecha), req);
    }
}
