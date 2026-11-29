package com.pqrs.modelo;

import com.pqrs.dominio.Rol;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "usuario")
public class Usuario {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String nombre;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Rol rol;

    @ManyToOne
    @JoinColumn(name = "area_id")
    private Area area;

    @Column(nullable = false)
    private boolean activo = true;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn;

    protected Usuario() {}

    public Usuario(String nombre, String email, String passwordHash, Rol rol, Area area, LocalDateTime creadoEn) {
        this.nombre = nombre;
        this.email = email;
        this.passwordHash = passwordHash;
        this.rol = rol;
        this.area = area;
        this.creadoEn = creadoEn;
    }

    public void actualizar(String nombre, Rol rol, Area area, boolean activo) {
        this.nombre = nombre;
        this.rol = rol;
        this.area = area;
        this.activo = activo;
    }

    public void cambiarPasswordHash(String nuevoHash) { this.passwordHash = nuevoHash; }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Rol getRol() { return rol; }
    public Area getArea() { return area; }
    public boolean isActivo() { return activo; }
}
