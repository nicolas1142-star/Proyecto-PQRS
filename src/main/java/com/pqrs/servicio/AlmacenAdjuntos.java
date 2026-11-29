package com.pqrs.servicio;

import com.pqrs.dominio.CifradoAesGcm;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Guarda y lee archivos CIFRADOS (AES-256-GCM) en disco. El nombre en disco es un UUID, nunca el del usuario. */
@Component
public class AlmacenAdjuntos {
    private final Path directorio;
    private final CifradoAesGcm cifrado;

    public AlmacenAdjuntos(@Value("${pqrs.adjuntos.directorio:./data/adjuntos}") String directorio,
                           CifradoAesGcm cifrado) throws IOException {
        this.directorio = Path.of(directorio).toAbsolutePath().normalize();
        this.cifrado = cifrado;
        Files.createDirectories(this.directorio);
    }

    /** @return el nombre con el que quedó guardado (UUID.enc). */
    public String guardar(byte[] plano) {
        String nombre = UUID.randomUUID() + ".enc";
        try {
            Files.write(resolver(nombre), cifrado.cifrar(plano, nombre), StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el adjunto.", e);
        }
        return nombre;
    }

    public byte[] leer(String nombre) {
        try {
            return cifrado.descifrar(Files.readAllBytes(resolver(nombre)), nombre);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el adjunto.", e);
        }
    }

    public void borrarSilencioso(String nombre) {
        try {
            Files.deleteIfExists(resolver(nombre));
        } catch (IOException | RuntimeException ignorado) {
            // limpieza de huérfanos: no debe tapar el error original
        }
    }

    private Path resolver(String nombre) {
        Path p = directorio.resolve(nombre).normalize();
        if (!p.startsWith(directorio)) throw new IllegalArgumentException("Ruta de adjunto inválida.");
        return p;
    }
}
