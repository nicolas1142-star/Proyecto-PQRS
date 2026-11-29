package com.pqrs.api.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Contratos JSON de la API (lo que ve el frontend). */
public final class Dtos {
    private Dtos() {}

    // ---------- público ----------
    public record RadicarResponse(String radicado, String estado, LocalDateTime fechaRadicacion, String mensaje) {}

    /** Solo datos públicos: sin correo, sin descripción, sin adjuntos y con el nombre enmascarado. */
    public record ConsultaPublicaResponse(String radicado, String nombre, String tipo, String estado,
                                          LocalDateTime fechaRegistro, String respuesta) {}

    // ---------- sesión ----------
    public record LoginRequest(String email, String password) {}
    public record SesionResponse(Long id, String nombre, String email, String rol, String area) {}
    public record CambiarClaveRequest(String actual, String nueva) {}

    // ---------- peticiones de gestión ----------
    public record ValidarRequest(String tipo, String observaciones) {}
    public record RechazarRequest(String motivo) {}
    public record AsignarRequest(Long areaId, Long responsableId, String prioridad) {}
    public record CambiarEstadoRequest(String estado, String respuesta) {}
    public record ComentarioRequest(String texto) {}
    public record ReasignarRequest(Long responsableId) {}

    // ---------- respuestas de gestión ----------
    public record AreaResumen(Long id, String nombre) {}
    public record ResponsableResumen(Long id, String nombre, String area) {}
    public record AdjuntoInfo(Long id, String nombre, String tipo, long tamanoBytes) {}
    public record EventoDto(LocalDateTime fecha, String usuario, String rol, String accion, String detalle) {}
    public record EstadoOpcion(String valor, String etiqueta) {}

    public record PqrsResumen(String radicado, String tipoOriginal, String tipoClasificado,
                              String estadoCodigo, String estado, boolean validada,
                              String prioridad, String area, String responsable,
                              LocalDateTime fechaRadicacion, LocalDate fechaLimite, String semaforo) {}

    public record PqrsDetalle(PqrsResumen resumen, String nombreSolicitante, String emailSolicitante,
                              String descripcion, List<AdjuntoInfo> adjuntos, String respuesta,
                              List<EventoDto> historial, List<EstadoOpcion> siguientesEstados) {}

    // ---------- supervisor: alertas, dashboard, reportes ----------
    public record AlertaDto(Long id, String radicado, String tipo, String estado, String prioridad, String area,
                            String responsable, LocalDate fechaLimite, int diasRetraso,
                            LocalDateTime creadaEn, boolean vista) {}

    public record Conteo(String clave, long total) {}

    public record Dashboard(long total, long abiertas, long enTiempo, long proximasAVencer, long vencidas,
                            long cumplidas, long incumplidas, Double porcentajeCumplimiento,
                            Double tiempoPromedioRespuestaDias, long alertasSinVer,
                            List<Conteo> porEstado, List<Conteo> porTipo, List<Conteo> porArea) {}

    public record FilaReporte(String radicado, String tipo, String estado, String area, String responsable,
                              String prioridad, LocalDateTime fechaRadicacion, LocalDate fechaLimite,
                              LocalDateTime fechaRespuesta, String cumplimiento, int diasRetraso) {}

    // ---------- administración ----------
    public record UsuarioAdmin(Long id, String nombre, String email, String rol, Long areaId, String area, boolean activo) {}
    public record CrearUsuarioRequest(String nombre, String email, String rol, Long areaId, String password) {}
    public record ActualizarUsuarioRequest(String nombre, String rol, Long areaId, Boolean activo) {}
    public record ClaveRequest(String nueva) {}

    public record AreaAdmin(Long id, String nombre, boolean activa) {}
    public record AreaRequest(String nombre, Boolean activa) {}

    public record SlaItem(Long id, String tipo, String prioridad, int diasHabiles) {}
    public record SlaRequest(Integer diasHabiles) {}

    public record FestivoItem(LocalDate fecha, String descripcion, boolean activo) {}
    public record FestivoRequest(String fecha, String descripcion, Boolean activo) {}
}
