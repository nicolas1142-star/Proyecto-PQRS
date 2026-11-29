package com.pqrs.servicio;

import com.pqrs.api.dto.Dtos.*;
import com.pqrs.dominio.Actor;
import com.pqrs.dominio.NoEncontradoException;
import com.pqrs.dominio.ReglaNegocioException;
import com.pqrs.dominio.Rol;
import com.pqrs.dominio.ValidacionException;
import com.pqrs.dominio.ValidadorClave;
import com.pqrs.dominio.ValidadorSolicitud;
import com.pqrs.modelo.Area;
import com.pqrs.modelo.ConfigSla;
import com.pqrs.modelo.Festivo;
import com.pqrs.modelo.Usuario;
import com.pqrs.repositorio.AreaRepository;
import com.pqrs.repositorio.ConfigSlaRepository;
import com.pqrs.repositorio.FestivoRepository;
import com.pqrs.repositorio.UsuarioRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Configuración (RF-17, RNF-13): usuarios, áreas, plazos y festivos, sin tocar código. Nada se borra: se desactiva. */
@Service
public class AdminServicio {
    private final UsuarioRepository usuarioRepo;
    private final AreaRepository areaRepo;
    private final ConfigSlaRepository slaRepo;
    private final FestivoRepository festivoRepo;
    private final PasswordEncoder encoder;
    private final Clock clock;

    public AdminServicio(UsuarioRepository usuarioRepo, AreaRepository areaRepo, ConfigSlaRepository slaRepo,
                         FestivoRepository festivoRepo, PasswordEncoder encoder, Clock clock) {
        this.usuarioRepo = usuarioRepo;
        this.areaRepo = areaRepo;
        this.slaRepo = slaRepo;
        this.festivoRepo = festivoRepo;
        this.encoder = encoder;
        this.clock = clock;
    }

    // ===================== USUARIOS =====================

    @Transactional(readOnly = true)
    public List<UsuarioAdmin> usuarios() {
        return usuarioRepo.findAllByOrderByNombreAsc().stream().map(AdminServicio::aDto).toList();
    }

    @Transactional
    public UsuarioAdmin crearUsuario(CrearUsuarioRequest req) {
        Map<String, String> err = new LinkedHashMap<>();
        String nombre = req.nombre() == null ? "" : req.nombre().trim();
        if (nombre.isEmpty()) err.put("nombre", "El nombre es obligatorio.");
        else if (nombre.length() > 150) err.put("nombre", "El nombre es demasiado largo.");

        String email = req.email() == null ? "" : req.email().trim().toLowerCase(Locale.ROOT);
        if (!ValidadorSolicitud.emailValido(email)) err.put("email", "Correo no válido.");

        Rol rol = Rol.parsear(req.rol()).orElse(null);
        if (rol == null) err.put("rol", "Selecciona un rol válido.");

        Area area = null;
        if (rol == Rol.RESPONSABLE) {
            area = req.areaId() == null ? null : areaRepo.findById(req.areaId()).filter(Area::isActiva).orElse(null);
            if (area == null) err.put("areaId", "Un responsable debe pertenecer a un área activa.");
        }
        String errClave = ValidadorClave.validar(req.password());
        if (errClave != null) err.put("password", errClave);
        if (err.isEmpty() && usuarioRepo.existsByEmail(email)) err.put("email", "Ya existe una cuenta con ese correo.");
        if (!err.isEmpty()) throw new ValidacionException(err);

        return aDto(usuarioRepo.save(new Usuario(nombre, email, encoder.encode(req.password()), rol, area, LocalDateTime.now(clock))));
    }

    @Transactional
    public UsuarioAdmin actualizarUsuario(Long id, ActualizarUsuarioRequest req, Actor admin) {
        Usuario u = usuarioRepo.findById(id).orElseThrow(() -> new NoEncontradoException("No existe el usuario."));

        String nombre = req.nombre() == null ? u.getNombre() : req.nombre().trim();
        Rol rol = req.rol() == null ? u.getRol() : Rol.parsear(req.rol())
            .orElseThrow(() -> new ValidacionException("rol", "Rol no válido."));
        boolean activo = req.activo() == null ? u.isActivo() : req.activo();
        if (nombre.isEmpty() || nombre.length() > 150) throw new ValidacionException("nombre", "Nombre no válido.");

        if (u.getId().equals(admin.id()) && (rol != u.getRol() || !activo))
            throw new ReglaNegocioException("No puedes cambiar tu propio rol ni desactivar tu cuenta.");
        boolean dejaDeSerAdminActivo = u.getRol() == Rol.ADMIN && u.isActivo() && (rol != Rol.ADMIN || !activo);
        if (dejaDeSerAdminActivo && usuarioRepo.findByRolAndActivoTrue(Rol.ADMIN).size() <= 1)
            throw new ReglaNegocioException("Debe quedar al menos un administrador activo.");

        Area area = null;
        if (rol == Rol.RESPONSABLE) {
            Long areaId = req.areaId() != null ? req.areaId() : (u.getArea() == null ? null : u.getArea().getId());
            area = areaId == null ? null : areaRepo.findById(areaId).filter(Area::isActiva).orElse(null);
            if (area == null) throw new ValidacionException("areaId", "Un responsable debe pertenecer a un área activa.");
        }
        u.actualizar(nombre, rol, area, activo);
        return aDto(usuarioRepo.save(u));
    }

    @Transactional
    public void restablecerClave(Long id, ClaveRequest req) {
        Usuario u = usuarioRepo.findById(id).orElseThrow(() -> new NoEncontradoException("No existe el usuario."));
        String err = ValidadorClave.validar(req == null ? null : req.nueva());
        if (err != null) throw new ValidacionException("nueva", err);
        u.cambiarPasswordHash(encoder.encode(req.nueva()));
        usuarioRepo.save(u);
    }

    /** Cualquier usuario interno cambia SU contraseña (exige la actual). */
    @Transactional
    public void cambiarClavePropia(Actor actor, CambiarClaveRequest req) {
        Usuario u = usuarioRepo.findById(actor.id()).orElseThrow(() -> new NoEncontradoException("No existe el usuario."));
        if (req == null || req.actual() == null || !encoder.matches(req.actual(), u.getPasswordHash()))
            throw new ValidacionException("actual", "La contraseña actual no es correcta.");
        String err = ValidadorClave.validar(req.nueva());
        if (err != null) throw new ValidacionException("nueva", err);
        if (req.nueva().equals(req.actual())) throw new ValidacionException("nueva", "La nueva contraseña debe ser distinta de la actual.");
        u.cambiarPasswordHash(encoder.encode(req.nueva()));
        usuarioRepo.save(u);
    }

    // ===================== ÁREAS =====================

    @Transactional(readOnly = true)
    public List<AreaAdmin> areas() {
        return areaRepo.findAllByOrderByNombreAsc().stream().map(a -> new AreaAdmin(a.getId(), a.getNombre(), a.isActiva())).toList();
    }

    @Transactional
    public AreaAdmin crearArea(AreaRequest req) {
        String nombre = nombreArea(req);
        if (areaRepo.findByNombre(nombre).isPresent()) throw new ValidacionException("nombre", "Ya existe un área con ese nombre.");
        Area a = areaRepo.save(new Area(nombre));
        return new AreaAdmin(a.getId(), a.getNombre(), a.isActiva());
    }

    @Transactional
    public AreaAdmin actualizarArea(Long id, AreaRequest req) {
        Area a = areaRepo.findById(id).orElseThrow(() -> new NoEncontradoException("No existe el área."));
        String nombre = req.nombre() == null ? a.getNombre() : nombreArea(req);
        areaRepo.findByNombre(nombre).filter(otra -> !otra.getId().equals(id))
            .ifPresent(x -> { throw new ValidacionException("nombre", "Ya existe un área con ese nombre."); });
        boolean activa = req.activa() == null ? a.isActiva() : req.activa();
        if (!activa && a.isActiva() && !usuarioRepo.findByRolAndActivoTrueAndArea_Id(Rol.RESPONSABLE, id).isEmpty())
            throw new ReglaNegocioException("No se puede desactivar: el área tiene responsables activos. Muévelos o desactívalos primero.");
        a.actualizar(nombre, activa);
        areaRepo.save(a);
        return new AreaAdmin(a.getId(), a.getNombre(), a.isActiva());
    }

    private static String nombreArea(AreaRequest req) {
        String n = req == null || req.nombre() == null ? "" : req.nombre().trim();
        if (n.isEmpty() || n.length() > 100) throw new ValidacionException("nombre", "El nombre del área es obligatorio (máximo 100 caracteres).");
        return n;
    }

    // ===================== PLAZOS (SLA) =====================

    @Transactional(readOnly = true)
    public List<SlaItem> sla() {
        return slaRepo.findAll().stream()
            .sorted(Comparator.comparing(ConfigSla::getTipo).thenComparing(ConfigSla::getPrioridad))   // orden del enum
            .map(c -> new SlaItem(c.getId(), c.getTipo().etiqueta(), c.getPrioridad().etiqueta(), c.getDiasHabiles()))
            .toList();
    }

    /** Solo afecta a las asignaciones FUTURAS: las fechas límite ya calculadas no se reescriben. */
    @Transactional
    public SlaItem actualizarSla(Long id, SlaRequest req) {
        ConfigSla c = slaRepo.findById(id).orElseThrow(() -> new NoEncontradoException("No existe ese plazo."));
        if (req == null || req.diasHabiles() == null || req.diasHabiles() < 1 || req.diasHabiles() > 90)
            throw new ValidacionException("diasHabiles", "Los días hábiles deben estar entre 1 y 90.");
        c.setDiasHabiles(req.diasHabiles());
        slaRepo.save(c);
        return new SlaItem(c.getId(), c.getTipo().etiqueta(), c.getPrioridad().etiqueta(), c.getDiasHabiles());
    }

    // ===================== FESTIVOS =====================

    @Transactional(readOnly = true)
    public List<FestivoItem> festivos() {
        return festivoRepo.findAll().stream().sorted(Comparator.comparing(Festivo::getFecha))
            .map(f -> new FestivoItem(f.getFecha(), f.getDescripcion(), f.isActivo())).toList();
    }

    @Transactional
    public FestivoItem agregarFestivo(FestivoRequest req) {
        LocalDate fecha = parsearFecha(req == null ? null : req.fecha());
        String desc = req.descripcion() == null ? "" : req.descripcion().trim();
        if (desc.isEmpty() || desc.length() > 100) throw new ValidacionException("descripcion", "La descripción es obligatoria (máximo 100 caracteres).");
        Festivo f = festivoRepo.findById(fecha).orElse(null);
        if (f == null) f = new Festivo(fecha, desc); else f.actualizar(desc, true);
        festivoRepo.save(f);
        return new FestivoItem(f.getFecha(), f.getDescripcion(), f.isActivo());
    }

    @Transactional
    public FestivoItem cambiarFestivo(LocalDate fecha, FestivoRequest req) {
        Festivo f = festivoRepo.findById(fecha).orElseThrow(() -> new NoEncontradoException("No existe ese festivo."));
        boolean activo = req == null || req.activo() == null ? f.isActivo() : req.activo();
        f.actualizar(f.getDescripcion(), activo);
        festivoRepo.save(f);
        return new FestivoItem(f.getFecha(), f.getDescripcion(), f.isActivo());
    }

    public static LocalDate parsearFecha(String valor) {
        try {
            return LocalDate.parse(valor == null ? "" : valor.trim());
        } catch (DateTimeParseException e) {
            throw new ValidacionException("fecha", "Fecha no válida (use AAAA-MM-DD).");
        }
    }

    private static UsuarioAdmin aDto(Usuario u) {
        return new UsuarioAdmin(u.getId(), u.getNombre(), u.getEmail(), u.getRol().name().toLowerCase(Locale.ROOT),
            u.getArea() == null ? null : u.getArea().getId(), u.getArea() == null ? null : u.getArea().getNombre(), u.isActivo());
    }
}
