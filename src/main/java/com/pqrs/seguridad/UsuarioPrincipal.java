package com.pqrs.seguridad;

import com.pqrs.dominio.Actor;
import com.pqrs.dominio.Rol;
import com.pqrs.modelo.Usuario;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** Usuario autenticado que vive en la sesión del servidor. */
public class UsuarioPrincipal implements UserDetails {
    private final Long id;
    private final String nombre;
    private final String email;
    private final String passwordHash;
    private final Rol rol;
    private final Long areaId;
    private final String areaNombre;
    private final boolean activo;

    public UsuarioPrincipal(Usuario u) {
        this.id = u.getId();
        this.nombre = u.getNombre();
        this.email = u.getEmail();
        this.passwordHash = u.getPasswordHash();
        this.rol = u.getRol();
        this.areaId = u.getArea() == null ? null : u.getArea().getId();
        this.areaNombre = u.getArea() == null ? null : u.getArea().getNombre();
        this.activo = u.isActivo();
    }

    public Actor actor() { return new Actor(id, nombre, rol, areaId); }
    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public Rol getRol() { return rol; }
    public String getAreaNombre() { return areaNombre; }

    @Override public Collection<? extends GrantedAuthority> getAuthorities() { return List.of(new SimpleGrantedAuthority("ROLE_" + rol.name())); }
    @Override public String getPassword() { return passwordHash; }
    @Override public String getUsername() { return email; }
    @Override public boolean isEnabled() { return activo; }
}
