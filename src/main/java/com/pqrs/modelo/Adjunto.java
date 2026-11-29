package com.pqrs.modelo;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import org.hibernate.annotations.Immutable;

/** Metadatos del adjunto. El archivo vive CIFRADO en disco (AlmacenAdjuntos), no en la base de datos. */
@Entity
@Immutable
@Table(name = "adjunto")
public class Adjunto {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pqrs_id", nullable = false)
    private Long pqrsId;

    @Column(name = "nombre_original", nullable = false, length = 150)
    private String nombreOriginal;

    @Column(name = "tipo_mime", nullable = false, length = 50)
    private String tipoMime;

    @Column(name = "tamano_bytes", nullable = false)
    private long tamanoBytes;

    @Column(name = "nombre_almacen", nullable = false, length = 80)
    private String nombreAlmacen;

    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    protected Adjunto() {}

    public Adjunto(Long pqrsId, String nombreOriginal, String tipoMime, long tamanoBytes, String nombreAlmacen, String sha256, LocalDateTime creadoEn) {
        this.pqrsId = pqrsId;
        this.nombreOriginal = nombreOriginal;
        this.tipoMime = tipoMime;
        this.tamanoBytes = tamanoBytes;
        this.nombreAlmacen = nombreAlmacen;
        this.sha256 = sha256;
        this.creadoEn = creadoEn;
    }

    public Long getId() { return id; }
    public Long getPqrsId() { return pqrsId; }
    public String getNombreOriginal() { return nombreOriginal; }
    public String getTipoMime() { return tipoMime; }
    public long getTamanoBytes() { return tamanoBytes; }
    public String getNombreAlmacen() { return nombreAlmacen; }
    public String getSha256() { return sha256; }
}
