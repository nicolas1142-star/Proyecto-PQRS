package com.pqrs.servicio;

import com.pqrs.api.dto.Dtos.ConsultaPublicaResponse;
import com.pqrs.api.dto.Dtos.RadicarResponse;
import com.pqrs.dominio.EnmascaradorNombre;
import com.pqrs.dominio.FormatoRadicado;
import com.pqrs.dominio.NoEncontradoException;
import com.pqrs.dominio.TipoPqrs;
import com.pqrs.dominio.ValidacionException;
import com.pqrs.dominio.ValidadorArchivo;
import com.pqrs.dominio.ValidadorSolicitud;
import com.pqrs.modelo.Adjunto;
import com.pqrs.modelo.Pqrs;
import com.pqrs.modelo.PqrsEvento;
import com.pqrs.modelo.Respuesta;
import com.pqrs.repositorio.AdjuntoRepository;
import com.pqrs.repositorio.EventoRepository;
import com.pqrs.repositorio.PqrsRepository;
import com.pqrs.repositorio.RespuestaRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Casos de uso PÚBLICOS (sin sesión): radicar y consultar. */
@Service
public class RadicacionServicio {
    private final PqrsRepository pqrsRepo;
    private final AdjuntoRepository adjuntoRepo;
    private final EventoRepository eventoRepo;
    private final RespuestaRepository respuestaRepo;
    private final SecuenciaRadicado secuencia;
    private final AlmacenAdjuntos almacen;
    private final Clock clock;

    public RadicacionServicio(PqrsRepository pqrsRepo, AdjuntoRepository adjuntoRepo, EventoRepository eventoRepo,
                              RespuestaRepository respuestaRepo, SecuenciaRadicado secuencia,
                              AlmacenAdjuntos almacen, Clock clock) {
        this.pqrsRepo = pqrsRepo;
        this.adjuntoRepo = adjuntoRepo;
        this.eventoRepo = eventoRepo;
        this.respuestaRepo = respuestaRepo;
        this.secuencia = secuencia;
        this.almacen = almacen;
        this.clock = clock;
    }

    private record ArchivoLeido(String nombre, byte[] contenido, String tipoMime) {}

    @Transactional
    public RadicarResponse radicar(String tipo, String nombre, String email, String descripcion,
                                   boolean autorizaTratamientoDatos, List<MultipartFile> archivos) {
        // 1) Validación completa en el servidor (el cliente puede evadirse)
        Map<String, String> errores = new LinkedHashMap<>(ValidadorSolicitud.validar(tipo, nombre, email, descripcion));

        // RNF-04: sin autorización expresa de tratamiento de datos personales no se radica.
        if (!autorizaTratamientoDatos) errores.put("autorizacion", "Debes autorizar el tratamiento de tus datos personales para continuar.");

        List<MultipartFile> subidos = new ArrayList<>();
        if (archivos != null) for (MultipartFile f : archivos) if (f != null && !f.isEmpty()) subidos.add(f);

        List<ArchivoLeido> leidos = new ArrayList<>();
        String errCantidad = ValidadorArchivo.validarCantidad(subidos.size());
        if (errCantidad != null) {
            errores.put("evidencia", errCantidad);
        } else {
            for (MultipartFile f : subidos) {
                byte[] bytes = leer(f);
                String nombreSeguro = ValidadorArchivo.nombreSeguro(f.getOriginalFilename());
                String err = ValidadorArchivo.validar(nombreSeguro, bytes);
                if (err != null) { errores.put("evidencia", err); break; }
                leidos.add(new ArchivoLeido(nombreSeguro, bytes, ValidadorArchivo.detectarTipo(bytes).orElseThrow()));
            }
        }
        if (!errores.isEmpty()) throw new ValidacionException(errores);

        // 2) Radicado único
        LocalDateTime ahora = LocalDateTime.now(clock);
        String radicado = FormatoRadicado.formatear(ahora.getYear(), secuencia.siguiente(ahora.getYear()));

        Pqrs p = pqrsRepo.save(new Pqrs(radicado, TipoPqrs.parsear(tipo).orElseThrow(),
            nombre.trim(), email.trim().toLowerCase(), descripcion.trim(), ahora));

        // 3) Adjuntos cifrados. Si la transacción no termina en commit, se borran los archivos huérfanos.
        List<String> guardados = new ArrayList<>();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) guardados.forEach(almacen::borrarSilencioso);
            }
        });
        for (ArchivoLeido a : leidos) {
            String enDisco = almacen.guardar(a.contenido());
            guardados.add(enDisco);
            adjuntoRepo.save(new Adjunto(p.getId(), a.nombre(), a.tipoMime(), a.contenido().length,
                enDisco, sha256(a.contenido()), ahora));
        }

        eventoRepo.save(PqrsEvento.ciudadano(p.getId(), p.getNombreSolicitante(), "RADICADA",
            "Solicitud radicada con " + leidos.size() + " adjunto(s). El solicitante autorizó el tratamiento de sus datos personales.", ahora));

        return new RadicarResponse(radicado, p.getEstado().etiqueta(), ahora,
            "Guarda tu número de radicado para hacerle seguimiento.");
    }

    /** Consulta pública: SOLO datos públicos. Un radicado inexistente nunca revela datos de otro caso. */
    @Transactional(readOnly = true)
    public ConsultaPublicaResponse consultar(String radicadoIngresado) {
        String radicado = FormatoRadicado.normalizar(radicadoIngresado);
        if (!FormatoRadicado.esValido(radicado))
            throw new ValidacionException("radicado", "El formato del radicado no es válido. Ejemplo: PQRS-2026-000001");

        Pqrs p = pqrsRepo.findByRadicado(radicado)
            .orElseThrow(() -> new NoEncontradoException("No existe una solicitud con ese radicado."));

        String respuesta = respuestaRepo.findFirstByPqrsIdOrderByIdDesc(p.getId()).map(Respuesta::getTexto).orElse(null);
        TipoPqrs tipo = p.getTipoClasificado() != null ? p.getTipoClasificado() : p.getTipoOriginal();

        return new ConsultaPublicaResponse(p.getRadicado(), EnmascaradorNombre.enmascarar(p.getNombreSolicitante()),
            tipo.etiqueta(), p.getEstado().etiqueta(), p.getFechaRadicacion(), respuesta);
    }

    private static byte[] leer(MultipartFile f) {
        try {
            return f.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el archivo recibido.", e);
        }
    }

    private static String sha256(byte[] datos) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
