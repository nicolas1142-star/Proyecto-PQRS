package com.pqrs.servicio;

import com.pqrs.api.dto.Dtos.*;
import com.pqrs.dominio.Actor;
import com.pqrs.dominio.Estado;
import com.pqrs.dominio.FormatoRadicado;
import com.pqrs.dominio.MaquinaEstados;
import com.pqrs.dominio.MaquinaEstados.Contexto;
import com.pqrs.dominio.NoEncontradoException;
import com.pqrs.dominio.Prioridad;
import com.pqrs.dominio.ProhibidoException;
import com.pqrs.dominio.ReglaNegocioException;
import com.pqrs.dominio.Rol;
import com.pqrs.dominio.SlaCalculator.Semaforo;
import com.pqrs.dominio.TipoPqrs;
import com.pqrs.dominio.ValidacionException;
import com.pqrs.dominio.ValidadorSolicitud;
import com.pqrs.modelo.Adjunto;
import com.pqrs.modelo.Area;
import com.pqrs.modelo.Pqrs;
import com.pqrs.modelo.PqrsEvento;
import com.pqrs.modelo.Respuesta;
import com.pqrs.modelo.Usuario;
import com.pqrs.repositorio.AdjuntoRepository;
import com.pqrs.repositorio.AreaRepository;
import com.pqrs.repositorio.EventoRepository;
import com.pqrs.repositorio.PqrsRepository;
import com.pqrs.repositorio.RespuestaRepository;
import com.pqrs.repositorio.UsuarioRepository;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso INTERNOS. Todo cambio de estado pasa por MaquinaEstados y deja un evento en el historial.
 * El Actor sale de la sesión del servidor, nunca de lo que mande el cliente.
 */
@Service
public class GestionServicio {
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PqrsRepository pqrsRepo;
    private final UsuarioRepository usuarioRepo;
    private final AreaRepository areaRepo;
    private final EventoRepository eventoRepo;
    private final RespuestaRepository respuestaRepo;
    private final AdjuntoRepository adjuntoRepo;
    private final SlaServicio sla;
    private final AlmacenAdjuntos almacen;
    private final Clock clock;

    public GestionServicio(PqrsRepository pqrsRepo, UsuarioRepository usuarioRepo, AreaRepository areaRepo,
                           EventoRepository eventoRepo, RespuestaRepository respuestaRepo,
                           AdjuntoRepository adjuntoRepo, SlaServicio sla, AlmacenAdjuntos almacen, Clock clock) {
        this.pqrsRepo = pqrsRepo;
        this.usuarioRepo = usuarioRepo;
        this.areaRepo = areaRepo;
        this.eventoRepo = eventoRepo;
        this.respuestaRepo = respuestaRepo;
        this.adjuntoRepo = adjuntoRepo;
        this.sla = sla;
        this.almacen = almacen;
        this.clock = clock;
    }

    public record Archivo(String nombre, String tipoMime, byte[] contenido) {}

    // =====================================================================
    // CONSULTAS
    // =====================================================================

    @Transactional(readOnly = true)
    public List<PqrsResumen> pendientesDeValidacion() {
        return resumir(pqrsRepo.findByEstadoAndValidadaFalseOrderByFechaRadicacionAsc(Estado.RADICADA));
    }

    /** Vista de seguimiento (analista, supervisor, admin). */
    @Transactional(readOnly = true)
    public List<PqrsResumen> listar(String estado) {
        if (estado == null || estado.isBlank()) return resumir(pqrsRepo.findAllByOrderByFechaRadicacionDesc());
        Estado e = Estado.parsear(estado).orElseThrow(() -> new ValidacionException("estado", "Estado no válido."));
        return resumir(pqrsRepo.findByEstadoOrderByFechaRadicacionDesc(e));
    }

    @Transactional(readOnly = true)
    public List<PqrsResumen> asignadasA(Actor actor) {
        return resumir(pqrsRepo.findByResponsable_IdOrderByFechaLimiteAsc(actor.id()));
    }

    @Transactional(readOnly = true)
    public PqrsDetalle detalle(String radicado, Actor actor) {
        return armarDetalle(obtenerVisiblePara(radicado, actor), actor);
    }

    @Transactional(readOnly = true)
    public List<AreaResumen> areas() {
        return areaRepo.findByActivaTrueOrderByNombreAsc().stream().map(a -> new AreaResumen(a.getId(), a.getNombre())).toList();
    }

    @Transactional(readOnly = true)
    public List<ResponsableResumen> responsables(Long areaId) {
        List<Usuario> us = areaId == null
            ? usuarioRepo.findByRolAndActivoTrue(Rol.RESPONSABLE)
            : usuarioRepo.findByRolAndActivoTrueAndArea_Id(Rol.RESPONSABLE, areaId);
        return us.stream()
            .map(u -> new ResponsableResumen(u.getId(), u.getNombre(), u.getArea() == null ? null : u.getArea().getNombre()))
            .toList();
    }

    // =====================================================================
    // ANALISTA: validar / rechazar / asignar
    // =====================================================================

    @Transactional
    public PqrsDetalle validar(String radicado, ValidarRequest req, Actor actor) {
        Pqrs p = obtener(radicado);
        if (p.getEstado() != Estado.RADICADA) throw new ReglaNegocioException("Solo se validan solicitudes en estado Radicada.");
        if (p.isValidada()) throw new ReglaNegocioException("La solicitud ya fue validada.");

        TipoPqrs tipo = TipoPqrs.parsear(req == null ? null : req.tipo()).orElseThrow(() -> new ValidacionException(
            "tipo", "Debes clasificar la solicitud como Petición, Queja, Reclamo o Sugerencia."));

        List<String> faltantes = ValidadorSolicitud.faltantes(p.getNombreSolicitante(), p.getEmailSolicitante(),
            p.getDescripcion(), (int) adjuntoRepo.countByPqrsId(p.getId()));
        if (!faltantes.isEmpty())
            throw new ReglaNegocioException("La solicitud está incompleta. Faltan: " + String.join(", ", faltantes)
                + ". Recházala indicando el motivo.");

        LocalDateTime ahora = LocalDateTime.now(clock);
        p.marcarValidada(tipo);
        pqrsRepo.save(p);

        String obs = req.observaciones() == null ? "" : req.observaciones().trim();
        String detalle = (tipo != p.getTipoOriginal() ? "Clasificación: " + p.getTipoOriginal().etiqueta() + " → " + tipo.etiqueta() + ". " : "Clasificada como "
            + tipo.etiqueta() + ". ") + obs;
        eventoRepo.save(PqrsEvento.de(p.getId(), actor, "VALIDADA", detalle.trim(), ahora));
        return armarDetalle(p, actor);
    }

    @Transactional
    public PqrsDetalle rechazar(String radicado, RechazarRequest req, Actor actor) {
        Pqrs p = obtener(radicado);
        String motivo = req == null || req.motivo() == null ? "" : req.motivo().trim();
        if (motivo.length() < 10) throw new ValidacionException("motivo", "Indica el motivo del rechazo (mínimo 10 caracteres).");

        MaquinaEstados.validar(p.getEstado(), Estado.RECHAZADA, actor.rol(), new Contexto(p.isValidada(), false, false));

        LocalDateTime ahora = LocalDateTime.now(clock);
        // El motivo queda como respuesta formal: el ciudadano lo ve en la consulta pública.
        respuestaRepo.save(new Respuesta(p.getId(), actor.id(), actor.nombre(), motivo, ahora));
        p.aplicarEstado(Estado.RECHAZADA);
        pqrsRepo.save(p);
        eventoRepo.save(PqrsEvento.de(p.getId(), actor, "RECHAZADA", motivo, ahora));
        return armarDetalle(p, actor);
    }

    @Transactional
    public PqrsDetalle asignar(String radicado, AsignarRequest req, Actor actor) {
        if (actor.rol() != Rol.ANALISTA) throw new ProhibidoException("Solo el analista asigna solicitudes.");
        Pqrs p = obtener(radicado);
        if (!p.isValidada()) throw new ReglaNegocioException("La solicitud debe estar validada antes de asignarla.");

        boolean primera = p.getEstado() == Estado.RADICADA;
        if (!primera && !MaquinaEstados.puedeReasignar(p.getEstado()))
            throw new ReglaNegocioException("Ya no se puede reasignar: la solicitud está en \"" + p.getEstado().etiqueta() + "\".");

        // Responsable, área y prioridad son obligatorios: si falta algo no se guarda nada.
        Map<String, String> faltan = new LinkedHashMap<>();
        if (req == null || req.areaId() == null) faltan.put("areaId", "Selecciona el área.");
        if (req == null || req.responsableId() == null) faltan.put("responsableId", "Selecciona el responsable.");
        Prioridad prioridad = req == null ? null : Prioridad.parsear(req.prioridad()).orElse(null);
        if (prioridad == null) faltan.put("prioridad", "La prioridad debe ser Alta, Media o Baja.");
        if (!faltan.isEmpty()) throw new ValidacionException(faltan);

        Area area = areaRepo.findById(req.areaId()).filter(Area::isActiva)
            .orElseThrow(() -> new ValidacionException("areaId", "Área no válida."));
        Usuario resp = usuarioRepo.findById(req.responsableId())
            .filter(u -> u.getRol() == Rol.RESPONSABLE && u.isActivo())
            .orElseThrow(() -> new ValidacionException("responsableId", "El responsable seleccionado no existe."));
        if (resp.getArea() == null || !resp.getArea().getId().equals(area.getId()))
            throw new ValidacionException("responsableId", "El responsable no pertenece al área seleccionada.");

        // Fecha límite por (tipo clasificado, prioridad), contada desde la radicación.
        LocalDate calculada = sla.calcularFechaLimite(p.getTipoClasificado(), prioridad, p.getFechaRadicacion().toLocalDate());
        LocalDate limite = calculada;
        String notaPlazo = "";
        if (p.getFechaLimite() != null && calculada.isAfter(p.getFechaLimite())) {
            limite = p.getFechaLimite();   // bajar la prioridad NO amplía el plazo (hueco del prototipo)
            notaPlazo = " (el plazo no se amplía al reasignar)";
        }

        if (primera) MaquinaEstados.validar(Estado.RADICADA, Estado.ASIGNADA, actor.rol(), new Contexto(true, true, false));

        LocalDateTime ahora = LocalDateTime.now(clock);
        String previoResp = p.getResponsable() == null ? null
            : p.getResponsable().getNombre() + " (" + p.getArea().getNombre() + ")";
        Prioridad previaPrioridad = p.getPrioridad();

        p.asignar(area, resp, prioridad, primera ? ahora : p.getFechaAsignacion(), limite);
        pqrsRepo.save(p);

        String vence = " · vence " + limite.format(FECHA) + notaPlazo;
        if (primera) {
            eventoRepo.save(PqrsEvento.de(p.getId(), actor, "ASIGNADA",
                resp.getNombre() + " · " + area.getNombre() + " · prioridad " + prioridad.etiqueta() + vence, ahora));
        } else {
            if (previoResp != null && !previoResp.equals(resp.getNombre() + " (" + area.getNombre() + ")"))
                eventoRepo.save(PqrsEvento.de(p.getId(), actor, "REASIGNADA",
                    previoResp + " → " + resp.getNombre() + " (" + area.getNombre() + ")", ahora));
            if (previaPrioridad != prioridad)
                eventoRepo.save(PqrsEvento.de(p.getId(), actor, "CAMBIO_PRIORIDAD",
                    previaPrioridad.etiqueta() + " → " + prioridad.etiqueta() + vence, ahora));
        }
        return armarDetalle(p, actor);
    }

    // =====================================================================
    // RESPONSABLE: gestionar SOLO sus casos
    // =====================================================================

    @Transactional
    public PqrsDetalle cambiarEstado(String radicado, CambiarEstadoRequest req, Actor actor) {
        Pqrs p = obtenerVisiblePara(radicado, actor);   // 404 si el caso no es de este responsable

        Estado nuevo = Estado.parsear(req == null ? null : req.estado())
            .orElseThrow(() -> new ValidacionException("estado", "Estado no válido."));
        String texto = req.respuesta() == null ? "" : req.respuesta().trim();

        boolean yaTiene = respuestaRepo.existsByPqrsId(p.getId());
        if (!texto.isEmpty() && nuevo != Estado.RESPONDIDA)
            throw new ReglaNegocioException("La respuesta solo se registra al pasar a Respondida.");
        if (!texto.isEmpty() && yaTiene)
            throw new ReglaNegocioException("La respuesta ya fue registrada y no puede modificarse.");
        if (!texto.isEmpty() && texto.length() < 10)
            throw new ValidacionException("respuesta", "La respuesta debe tener al menos 10 caracteres.");

        MaquinaEstados.validar(p.getEstado(), nuevo, actor.rol(),
            new Contexto(p.isValidada(), p.getResponsable() != null, yaTiene || !texto.isEmpty()));

        LocalDateTime ahora = LocalDateTime.now(clock);
        Estado anterior = p.getEstado();
        if (!texto.isEmpty()) {
            respuestaRepo.save(new Respuesta(p.getId(), actor.id(), actor.nombre(), texto, ahora));
            eventoRepo.save(PqrsEvento.de(p.getId(), actor, "RESPUESTA_REGISTRADA", "Respuesta formal registrada.", ahora));
        }
        p.aplicarEstado(nuevo);
        pqrsRepo.save(p);
        eventoRepo.save(PqrsEvento.de(p.getId(), actor, "CAMBIO_ESTADO", anterior.etiqueta() + " → " + nuevo.etiqueta(), ahora));
        return armarDetalle(p, actor);
    }

    @Transactional(readOnly = true)
    public List<ResponsableResumen> companeros(Actor actor) {
        if (actor.areaId() == null) return List.of();
        return usuarioRepo.findByRolAndActivoTrueAndArea_Id(Rol.RESPONSABLE, actor.areaId()).stream()
            .filter(u -> !u.getId().equals(actor.id()))
            .map(u -> new ResponsableResumen(u.getId(), u.getNombre(), u.getArea().getNombre())).toList();
    }

    /** RNF-15: el responsable puede reasignar a un compañero de SU área (no cambia área, prioridad ni plazo). */
    @Transactional
    public PqrsDetalle reasignarComoResponsable(String radicado, ReasignarRequest req, Actor actor) {
        if (actor.rol() != Rol.RESPONSABLE) throw new ProhibidoException("Solo un responsable reasigna dentro de su equipo.");
        Pqrs p = obtenerVisiblePara(radicado, actor);   // 404 si el caso no es suyo
        if (!MaquinaEstados.puedeReasignar(p.getEstado()))
            throw new ReglaNegocioException("Ya no se puede reasignar: la solicitud está en \"" + p.getEstado().etiqueta() + "\".");
        if (req == null || req.responsableId() == null) throw new ValidacionException("responsableId", "Selecciona a quién reasignar.");

        Usuario destino = usuarioRepo.findById(req.responsableId())
            .filter(u -> u.getRol() == Rol.RESPONSABLE && u.isActivo())
            .orElseThrow(() -> new ValidacionException("responsableId", "El responsable seleccionado no existe."));
        if (destino.getId().equals(actor.id())) throw new ReglaNegocioException("El caso ya está asignado a ti.");
        if (destino.getArea() == null || p.getArea() == null || !destino.getArea().getId().equals(p.getArea().getId()))
            throw new ValidacionException("responsableId", "Solo puedes reasignar a alguien de tu misma área.");

        String anterior = p.getResponsable().getNombre();
        p.reasignarResponsable(destino);
        pqrsRepo.save(p);
        eventoRepo.save(PqrsEvento.de(p.getId(), actor, "REASIGNADA",
            anterior + " → " + destino.getNombre() + " (" + destino.getArea().getNombre() + ")", LocalDateTime.now(clock)));
        // Al reasignar, el caso deja de ser visible para quien lo entregó: se devuelve la ficha como la vería el actor.
        return armarDetalleEntregado(p, actor);
    }

    // =====================================================================
    // COMENTARIOS INTERNOS (RF-07): visibles solo para el personal, nunca para el ciudadano
    // =====================================================================

    @Transactional
    public PqrsDetalle comentar(String radicado, ComentarioRequest req, Actor actor) {
        if (actor.rol() != Rol.ANALISTA && actor.rol() != Rol.RESPONSABLE)
            throw new ProhibidoException("Tu rol no puede agregar comentarios.");
        Pqrs p = obtenerVisiblePara(radicado, actor);
        String texto = req == null || req.texto() == null ? "" : req.texto().trim();
        if (texto.length() < 3 || texto.length() > 1000)
            throw new ValidacionException("texto", "El comentario debe tener entre 3 y 1000 caracteres.");
        if (p.getEstado().esFinal()) throw new ReglaNegocioException("La solicitud ya está cerrada o rechazada.");

        eventoRepo.save(PqrsEvento.de(p.getId(), actor, "COMENTARIO_INTERNO", texto, LocalDateTime.now(clock)));
        return armarDetalle(p, actor);
    }

    // =====================================================================
    // ADJUNTOS (descarga con control de acceso y registro en el historial)
    // =====================================================================

    @Transactional
    public Archivo descargarAdjunto(Long adjuntoId, Actor actor) {
        Adjunto a = adjuntoRepo.findById(adjuntoId).orElseThrow(() -> new NoEncontradoException("No existe el archivo."));
        Pqrs p = pqrsRepo.findById(a.getPqrsId()).orElseThrow(() -> new NoEncontradoException("No existe el archivo."));
        if (actor.rol() == Rol.RESPONSABLE
            && (p.getResponsable() == null || !p.getResponsable().getId().equals(actor.id())))
            throw new NoEncontradoException("No existe el archivo.");

        byte[] datos = almacen.leer(a.getNombreAlmacen());
        if (!sha256(datos).equals(a.getSha256()))
            throw new IllegalStateException("El archivo no coincide con su huella registrada (integridad).");

        eventoRepo.save(PqrsEvento.de(p.getId(), actor, "ADJUNTO_DESCARGADO", a.getNombreOriginal(), LocalDateTime.now(clock)));
        return new Archivo(a.getNombreOriginal(), a.getTipoMime(), datos);
    }

    // =====================================================================
    // internos
    // =====================================================================

    private Pqrs obtener(String radicado) {
        return pqrsRepo.findByRadicado(FormatoRadicado.normalizar(radicado))
            .orElseThrow(() -> new NoEncontradoException("No existe una solicitud con ese radicado."));
    }

    /** Responsable: solo lo suyo (la restricción va en la consulta). Los demás roles internos ven todo. */
    private Pqrs obtenerVisiblePara(String radicado, Actor actor) {
        String r = FormatoRadicado.normalizar(radicado);
        var encontrada = actor.rol() == Rol.RESPONSABLE
            ? pqrsRepo.findByRadicadoAndResponsable_Id(r, actor.id())
            : pqrsRepo.findByRadicado(r);
        return encontrada.orElseThrow(() -> new NoEncontradoException("No existe una solicitud con ese radicado."));
    }

    private List<PqrsResumen> resumir(List<Pqrs> lista) {
        LocalDate hoy = LocalDate.now(clock);
        Set<LocalDate> festivos = sla.festivos();   // una sola consulta para toda la lista
        return lista.stream().map(p -> resumen(p, hoy, festivos)).toList();
    }

    private PqrsResumen resumen(Pqrs p, LocalDate hoy, Set<LocalDate> festivos) {
        Semaforo s = sla.semaforo(p, hoy, festivos);
        return new PqrsResumen(p.getRadicado(), p.getTipoOriginal().etiqueta(),
            p.getTipoClasificado() == null ? null : p.getTipoClasificado().etiqueta(),
            p.getEstado().name(), p.getEstado().etiqueta(), p.isValidada(),
            p.getPrioridad() == null ? null : p.getPrioridad().etiqueta(),
            p.getArea() == null ? null : p.getArea().getNombre(),
            p.getResponsable() == null ? null : p.getResponsable().getNombre(),
            p.getFechaRadicacion(), p.getFechaLimite(), s == null ? null : s.etiqueta());
    }

    /** Tras reasignar, el responsable que entregó el caso ya no puede abrirlo: se le devuelve la ficha una última vez. */
    private PqrsDetalle armarDetalleEntregado(Pqrs p, Actor actor) { return armarDetalle(p, actor); }

    private PqrsDetalle armarDetalle(Pqrs p, Actor actor) {
        List<AdjuntoInfo> adjuntos = adjuntoRepo.findByPqrsId(p.getId()).stream()
            .map(a -> new AdjuntoInfo(a.getId(), a.getNombreOriginal(), a.getTipoMime(), a.getTamanoBytes())).toList();
        List<EventoDto> historial = eventoRepo.findByPqrsIdOrderByCreadoEnAscIdAsc(p.getId()).stream()
            .map(e -> new EventoDto(e.getCreadoEn(), e.getUsuarioNombre(), e.getRol(), e.getAccion(), e.getDetalle())).toList();
        String respuesta = respuestaRepo.findFirstByPqrsIdOrderByIdDesc(p.getId()).map(Respuesta::getTexto).orElse(null);
        List<EstadoOpcion> siguientes = MaquinaEstados.siguientes(p.getEstado(), actor.rol()).stream()
            .map(e -> new EstadoOpcion(e.name(), e.etiqueta())).toList();

        return new PqrsDetalle(resumen(p, LocalDate.now(clock), sla.festivos()), p.getNombreSolicitante(),
            p.getEmailSolicitante(), p.getDescripcion(), adjuntos, respuesta, historial, siguientes);
    }

    private static String sha256(byte[] datos) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
