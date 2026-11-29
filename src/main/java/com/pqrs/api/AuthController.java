package com.pqrs.api;

import com.pqrs.api.dto.Dtos.CambiarClaveRequest;
import com.pqrs.api.dto.Dtos.LoginRequest;
import com.pqrs.api.dto.Dtos.SesionResponse;
import com.pqrs.dominio.ValidacionException;
import com.pqrs.seguridad.UsuarioPrincipal;
import com.pqrs.servicio.AdminServicio;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthenticationManager authManager;
    private final SecurityContextRepository contextRepo;
    private final AdminServicio adminServicio;

    public AuthController(AuthenticationManager authManager, SecurityContextRepository contextRepo, AdminServicio adminServicio) {
        this.authManager = authManager;
        this.contextRepo = contextRepo;
        this.adminServicio = adminServicio;
    }

    @PostMapping("/login")
    public SesionResponse login(@RequestBody LoginRequest req, HttpServletRequest request, HttpServletResponse response) {
        if (req == null || req.email() == null || req.email().isBlank() || req.password() == null || req.password().isEmpty())
            throw new ValidacionException("general", "Ingresa tu correo y contraseña.");

        Authentication auth = authManager.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(req.email().trim().toLowerCase(Locale.ROOT), req.password()));

        if (request.getSession(false) != null) request.changeSessionId();   // evita fijación de sesión
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(auth);
        SecurityContextHolder.setContext(ctx);
        contextRepo.saveContext(ctx, request, response);

        return sesion((UsuarioPrincipal) auth.getPrincipal());
    }

    @GetMapping("/me")
    public SesionResponse me(@AuthenticationPrincipal UsuarioPrincipal u) { return sesion(u); }

    @PostMapping("/cambiar-clave")
    public ResponseEntity<Void> cambiarClave(@RequestBody CambiarClaveRequest req, @AuthenticationPrincipal UsuarioPrincipal u) {
        adminServicio.cambiarClavePropia(u.actor(), req);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response, Authentication auth) {
        new SecurityContextLogoutHandler().logout(request, response, auth);
        return ResponseEntity.noContent().build();
    }

    private static SesionResponse sesion(UsuarioPrincipal u) {
        return new SesionResponse(u.getId(), u.getNombre(), u.getUsername(), u.getRol().name().toLowerCase(Locale.ROOT), u.getAreaNombre());
    }
}
