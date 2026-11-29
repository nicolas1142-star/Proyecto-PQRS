// Único punto de contacto con el backend.
import { SESSION_KEY } from '../config.js';

const BASE = '/api';

async function pedir(ruta, { method = 'GET', json, form } = {}) {
  const opciones = { method, credentials: 'same-origin', headers: {} };
  if (json !== undefined) {
    opciones.headers['Content-Type'] = 'application/json';
    opciones.body = JSON.stringify(json);
  }
  if (form) opciones.body = form;        // FormData: el navegador pone el Content-Type con el boundary

  let r;
  try {
    r = await fetch(BASE + ruta, opciones);
  } catch {
    throw Object.assign(new Error('No hay conexión con el servidor.'), { status: 0, campos: {} });
  }

  const texto = await r.text();
  let datos = null;
  try { datos = texto ? JSON.parse(texto) : null; } catch { /* respuesta no JSON */ }

  // Sesión vencida en una ruta interna: limpiar la copia local y volver al login.
  if (r.status === 401 && !ruta.startsWith('/auth/login') && !ruta.startsWith('/publico')) {
    sessionStorage.removeItem(SESSION_KEY);
    location.href = 'login.html';
  }

  if (!r.ok) {
    const err = new Error(datos?.error ?? `Error ${r.status}`);
    err.status = r.status;
    err.campos = datos?.campos ?? {};     // { campo: mensaje } para pintar bajo cada input
    throw err;
  }
  return datos;
}

function consulta(filtros = {}) {
  const p = new URLSearchParams();
  for (const [k, v] of Object.entries(filtros)) if (v !== undefined && v !== null && v !== '') p.set(k, v);
  const s = p.toString();
  return s ? `?${s}` : '';
}

const post = (ruta, json) => pedir(ruta, { method: 'POST', json });
const put = (ruta, json) => pedir(ruta, { method: 'PUT', json });

export const api = {
  // ---- público (sin sesión) ----
  radicar: (formData) => pedir('/publico/pqrs', { method: 'POST', form: formData }),
  consultar: (radicado) => pedir(`/publico/pqrs/${encodeURIComponent(radicado)}`),

  // ---- sesión ----
  login: (email, password) => post('/auth/login', { email, password }),
  logout: () => pedir('/auth/logout', { method: 'POST' }),
  me: () => pedir('/auth/me'),
  cambiarClave: (actual, nueva) => post('/auth/cambiar-clave', { actual, nueva }),

  // ---- analista ----
  pendientes: () => pedir('/analista/pendientes'),
  responsables: (areaId) => pedir(`/analista/responsables${consulta({ areaId })}`),
  validar: (radicado, tipo, observaciones = '') => post(`/analista/pqrs/${radicado}/validar`, { tipo, observaciones }),
  rechazar: (radicado, motivo) => post(`/analista/pqrs/${radicado}/rechazar`, { motivo }),
  asignar: (radicado, areaId, responsableId, prioridad) =>
    post(`/analista/pqrs/${radicado}/asignar`, { areaId, responsableId, prioridad }),
  comentarAnalista: (radicado, texto) => post(`/analista/pqrs/${radicado}/comentario`, { texto }),

  // ---- responsable ----
  misCasos: () => pedir('/responsable/pqrs'),
  detalleMio: (radicado) => pedir(`/responsable/pqrs/${radicado}`),
  cambiarEstado: (radicado, estado, respuesta) => post(`/responsable/pqrs/${radicado}/estado`, { estado, respuesta }),
  companeros: () => pedir('/responsable/companeros'),
  reasignar: (radicado, responsableId) => post(`/responsable/pqrs/${radicado}/reasignar`, { responsableId }),
  comentarResponsable: (radicado, texto) => post(`/responsable/pqrs/${radicado}/comentario`, { texto }),

  // ---- seguimiento (analista / supervisor / admin) ----
  listar: (estado) => pedir(`/seguimiento/pqrs${consulta({ estado })}`),
  detalle: (radicado) => pedir(`/seguimiento/pqrs/${radicado}`),
  areas: () => pedir('/seguimiento/areas'),
  responsablesSeguimiento: (areaId) => pedir(`/seguimiento/responsables${consulta({ areaId })}`),

  // ---- supervisor / admin ----
  dashboard: () => pedir('/supervisor/dashboard'),
  alertas: () => pedir('/supervisor/alertas'),
  alertaVista: (id) => pedir(`/supervisor/alertas/${id}/vista`, { method: 'POST' }),
  recalcularAlertas: () => pedir('/supervisor/alertas/recalcular', { method: 'POST' }),
  reporte: (filtros) => pedir(`/supervisor/reporte${consulta(filtros)}`),
  urlReporteCsv: (filtros) => `${BASE}/supervisor/reporte.csv${consulta(filtros)}`,
  urlReporteXlsx: (filtros) => `${BASE}/supervisor/reporte.xlsx${consulta(filtros)}`,

  // ---- administración ----
  usuarios: () => pedir('/admin/usuarios'),
  crearUsuario: (u) => post('/admin/usuarios', u),
  actualizarUsuario: (id, cambios) => put(`/admin/usuarios/${id}`, cambios),
  restablecerClave: (id, nueva) => post(`/admin/usuarios/${id}/clave`, { nueva }),
  areasAdmin: () => pedir('/admin/areas'),
  crearArea: (nombre) => post('/admin/areas', { nombre }),
  actualizarArea: (id, cambios) => put(`/admin/areas/${id}`, cambios),
  sla: () => pedir('/admin/sla'),
  actualizarSla: (id, diasHabiles) => put(`/admin/sla/${id}`, { diasHabiles }),
  festivos: () => pedir('/admin/festivos'),
  agregarFestivo: (fecha, descripcion) => post('/admin/festivos', { fecha, descripcion }),
  cambiarFestivo: (fecha, activo) => put(`/admin/festivos/${fecha}`, { activo }),

  // Los adjuntos se descargan con un enlace normal (la cookie de sesión viaja sola)
  urlAdjunto: (id) => `${BASE}/adjuntos/${id}`,
};
