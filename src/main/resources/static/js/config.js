// Constantes de INTERFAZ. Las reglas reales (plazos, permisos, estados válidos) viven en el servidor.
export const TIPOS = ['Petición', 'Queja', 'Reclamo', 'Sugerencia'];
export const PRIORIDADES = ['Alta', 'Media', 'Baja'];

// Códigos que entiende la API (?estado=) con la etiqueta que ve el usuario (nombres del acta).
export const ESTADOS = [
  ['RADICADA', 'Radicada'], ['ASIGNADA', 'Asignada'], ['EN_GESTION', 'En Gestión'],
  ['RESPONDIDA', 'Respondida'], ['CERRADA', 'Atendida / Cerrada'], ['RECHAZADA', 'Rechazada'],
];

export const ARCHIVOS = {
  maxCantidad: 3,
  maxBytes: 5 * 1024 * 1024, // 5 MB (acta)
  tiposPermitidos: ['image/jpeg', 'image/png', 'application/pdf'],
};

// El ciudadano NO tiene rol: es público. Estos son los roles internos (coinciden con /api/auth/me).
export const ROLES = { ANALISTA: 'analista', RESPONSABLE: 'responsable', SUPERVISOR: 'supervisor', ADMIN: 'admin' };

// Solo una copia para pintar la interfaz; la sesión real es la cookie HttpOnly del servidor.
export const SESSION_KEY = 'pqrs_session';

export const PANEL_POR_ROL = {
  analista: 'analista.html',
  responsable: 'responsable.html',
  supervisor: 'supervisor.html',
  admin: 'admin.html',
};
