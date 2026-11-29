#!/usr/bin/env node
// SERVIDOR SIMULADO — NO ES EL BACKEND REAL.
// Sirve el frontend y simula la API en memoria para que pueda ver y usar las pantallas SIN Java ni Docker,
// y para probar la propia prueba de humo. Los datos se pierden al detenerlo. No cifra nada ni usa MySQL.
//
//   node scripts/servidor-simulado.mjs          → http://localhost:8080   (PORT=8081 para otro puerto)
// Usuarios (clave Cambiar123!): analista@pqrs.com · responsable1@pqrs.com · responsable2@pqrs.com · supervisor@pqrs.com · admin@pqrs.com
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

const PORT = Number(process.env.PORT ?? 8080);
const STATIC = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../src/main/resources/static');
const CLAVE = 'Cambiar123!';
const MIME = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8' };

// ------------------------------------------------------------------ datos en memoria
const areas = [{ id: 1, nombre: 'Atención al Cliente', activa: true }, { id: 2, nombre: 'Facturación', activa: true }, { id: 3, nombre: 'Soporte Técnico', activa: true }];
const usuarios = [
  ['Administrador', 'admin@pqrs.com', 'admin', null], ['Supervisor General', 'supervisor@pqrs.com', 'supervisor', null], ['Analista de PQRS', 'analista@pqrs.com', 'analista', null],
  ['María López', 'responsable1@pqrs.com', 'responsable', 1], ['Carlos Gómez', 'responsable2@pqrs.com', 'responsable', 2], ['Laura Rojas', 'responsable3@pqrs.com', 'responsable', 3],
].map(([nombre, email, rol, areaId], i) => ({ id: i + 1, nombre, email, rol, areaId, activo: true, clave: CLAVE }));
const TIPOS = ['Petición', 'Queja', 'Reclamo', 'Sugerencia'], PRIORIDADES = ['Alta', 'Media', 'Baja'];
const sla = []; let idSla = 1;
for (const t of TIPOS) for (const [p, d] of [['Alta', 5], ['Media', 10], ['Baja', 15]]) sla.push({ id: idSla++, tipo: t, prioridad: p, diasHabiles: d });
const festivos = [];
const casos = []; const respuestas = new Map(); const eventos = new Map(); const adjuntos = [];
const sesiones = new Map(); const ventanas = new Map();
const ESTADOS = { RADICADA: 'Radicada', ASIGNADA: 'Asignada', EN_GESTION: 'En Gestión', RESPONDIDA: 'Respondida', CERRADA: 'Atendida / Cerrada', RECHAZADA: 'Rechazada' };
const TRANS = { 'RADICADA>ASIGNADA': 'analista', 'RADICADA>RECHAZADA': 'analista', 'ASIGNADA>EN_GESTION': 'responsable', 'EN_GESTION>RESPONDIDA': 'responsable', 'RESPONDIDA>CERRADA': 'responsable' };

// ------------------------------------------------------------------ utilidades
const norm = (s) => String(s ?? '').trim().toLowerCase().normalize('NFD').replace(/\p{M}/gu, '');
const buscarEn = (lista, v) => lista.find((x) => norm(x) === norm(v));
const ahora = () => new Date().toISOString().slice(0, 23);
const hoy = () => new Date().toISOString().slice(0, 10);
const esHabil = (d) => d.getUTCDay() % 6 !== 0 && !festivos.some((f) => f.activo && f.fecha === d.toISOString().slice(0, 10));
function sumarHabiles(desde, n) { const d = new Date(desde + 'T00:00:00Z'); let c = 0; while (c < n) { d.setUTCDate(d.getUTCDate() + 1); if (esHabil(d)) c++; } return d.toISOString().slice(0, 10); }
function habilesEntre(a, b) { const d = new Date(a + 'T00:00:00Z'); const f = new Date(b + 'T00:00:00Z'); let n = 0; while (d < f) { d.setUTCDate(d.getUTCDate() + 1); if (esHabil(d)) n++; } return n; }
function semaforo(c) { if (!['ASIGNADA', 'EN_GESTION'].includes(c.estado) || !c.fechaLimite) return null; if (hoy() > c.fechaLimite) return 'Vencido'; return habilesEntre(hoy(), c.fechaLimite) <= 2 ? 'Próximo a vencer' : 'En tiempo'; }
const enmascarar = (n) => { const p = n.trim().split(/\s+/); return p.length === 1 ? p[0].slice(0, 2) + '****' : p[0] + ' ' + p.slice(1).map((x) => x[0] + '****').join(' '); };
const evento = (c, u, accion, detalle) => eventos.get(c.id).push({ fecha: ahora(), usuario: u?.nombre ?? c.nombre, rol: u ? u.rol.toUpperCase() : 'CIUDADANO', accion, detalle });
const tipoEf = (c) => c.tipoClasificado ?? c.tipoOriginal;
const area = (id) => areas.find((a) => a.id === id);
const usu = (id) => usuarios.find((u) => u.id === id);

class Err { constructor(status, error, campos = {}) { this.status = status; this.error = error; this.campos = campos; } }
const val = (campos) => new Err(400, 'Revisa los datos ingresados.', campos);
const regla = (m) => new Err(422, m);
const noExiste = () => new Err(404, 'No existe una solicitud con ese radicado.');

function resumen(c) {
  return { radicado: c.radicado, tipoOriginal: c.tipoOriginal, tipoClasificado: c.tipoClasificado, estadoCodigo: c.estado, estado: ESTADOS[c.estado], validada: c.validada,
    prioridad: c.prioridad, area: c.areaId ? area(c.areaId).nombre : null, responsable: c.responsableId ? usu(c.responsableId).nombre : null,
    fechaRadicacion: c.fechaRadicacion, fechaLimite: c.fechaLimite, semaforo: semaforo(c) };
}
function siguientes(c, rol) { return Object.entries(TRANS).filter(([k, r]) => k.startsWith(c.estado + '>') && r === rol).map(([k]) => k.split('>')[1]).map((v) => ({ valor: v, etiqueta: ESTADOS[v] })); }
function detalle(c, u) {
  return { resumen: resumen(c), nombreSolicitante: c.nombre, emailSolicitante: c.email, descripcion: c.descripcion,
    adjuntos: adjuntos.filter((a) => a.casoId === c.id).map((a) => ({ id: a.id, nombre: a.nombre, tipo: a.tipo, tamanoBytes: a.datos.length })),
    respuesta: respuestas.get(c.id)?.texto ?? null, historial: eventos.get(c.id), siguientesEstados: siguientes(c, u.rol).map((s) => ({ valor: s.valor, etiqueta: s.etiqueta })) };
}
const caso = (rad) => casos.find((c) => c.radicado === String(rad).trim().toUpperCase()) ?? (() => { throw noExiste(); })();
const casoDe = (rad, u) => { const c = caso(rad); if (u.rol === 'responsable' && c.responsableId !== u.id) throw noExiste(); return c; };

function cambioEstado(c, nuevo, u) {
  const rol = TRANS[`${c.estado}>${nuevo}`];
  if (!rol) throw regla(`Cambio de estado no permitido: ${ESTADOS[c.estado]} → ${ESTADOS[nuevo]}.`);
  if (rol !== u.rol) throw new Err(403, 'Tu rol no puede hacer este cambio de estado.');
}

// ------------------------------------------------------------------ rutas
const rutas = [];
const ruta = (metodo, patron, roles, fn) => rutas.push({ metodo, re: new RegExp('^' + patron.replace(/\{(\w+)\}/g, '(?<$1>[^/]+)') + '$'), roles, fn });

ruta('POST', '/api/publico/pqrs', null, async ({ form }) => {
  const g = (k) => form.get(k) ?? ''; const e = {};
  const tipo = buscarEn(TIPOS, g('tipo')); if (!tipo) e.tipo = 'Selecciona un tipo válido.';
  if (!String(g('nombre')).trim()) e.nombre = 'El nombre es obligatorio.';
  if (!/^\S+@\S+\.\S+$/.test(g('email'))) e.email = 'Correo no válido.';
  if (String(g('descripcion')).trim().length < 20) e.descripcion = 'Describe tu solicitud (mínimo 20 caracteres).';
  if (!['true', 'on'].includes(String(g('autorizacion')).toLowerCase())) e.autorizacion = 'Debes autorizar el tratamiento de tus datos personales para continuar.';
  const archivos = form.getAll('evidencia').filter((f) => f.size > 0);
  const subidos = [];
  if (!archivos.length) e.evidencia = 'Debes adjuntar al menos un archivo como evidencia.';
  else if (archivos.length > 3) e.evidencia = 'Máximo 3 archivos.';
  else for (const f of archivos) {
    const b = Buffer.from(await f.arrayBuffer());
    const t = b.slice(0, 5).toString() === '%PDF-' ? 'application/pdf' : b[0] === 0x89 && b.slice(1, 4).toString() === 'PNG' ? 'image/png' : b[0] === 0xFF && b[1] === 0xD8 ? 'image/jpeg' : null;
    if (b.length > 5 * 1024 * 1024) { e.evidencia = `"${f.name}" supera los 5 MB.`; break; }
    if (!t) { e.evidencia = `"${f.name}": solo se permite JPG, PNG o PDF.`; break; }
    subidos.push({ nombre: f.name.split(/[\\/]/).pop(), tipo: t, datos: b });
  }
  if (Object.keys(e).length) throw val(e);
  const anio = new Date().getFullYear();
  const c = { id: casos.length + 1, radicado: `PQRS-${anio}-${String(casos.length + 1).padStart(6, '0')}`, tipoOriginal: tipo, tipoClasificado: null, nombre: g('nombre').trim(), email: g('email').trim().toLowerCase(),
    descripcion: g('descripcion').trim(), fechaRadicacion: ahora(), estado: 'RADICADA', validada: false, prioridad: null, areaId: null, responsableId: null, fechaLimite: null };
  casos.push(c); eventos.set(c.id, []);
  subidos.forEach((a) => adjuntos.push({ id: adjuntos.length + 1, casoId: c.id, ...a }));
  evento(c, null, 'RADICADA', `Solicitud radicada con ${subidos.length} adjunto(s). El solicitante autorizó el tratamiento de sus datos personales.`);
  return [201, { radicado: c.radicado, estado: 'Radicada', fechaRadicacion: c.fechaRadicacion, mensaje: 'Guarda tu número de radicado para hacerle seguimiento.' }];
});
ruta('GET', '/api/publico/pqrs/{r}', null, ({ p }) => {
  const rad = p.r.trim().toUpperCase();
  if (!/^PQRS-\d{4}-\d{6}$/.test(rad)) throw new Err(400, 'Revisa los datos ingresados.', { radicado: 'El formato del radicado no es válido. Ejemplo: PQRS-2026-000001' });
  const c = caso(rad);
  return [200, { radicado: c.radicado, nombre: enmascarar(c.nombre), tipo: tipoEf(c), estado: ESTADOS[c.estado], fechaRegistro: c.fechaRadicacion, respuesta: respuestas.get(c.id)?.texto ?? null }];
});

ruta('POST', '/api/auth/login', null, ({ body, res }) => {
  const u = usuarios.find((x) => x.email === String(body?.email ?? '').trim().toLowerCase());
  if (!u || !u.activo || u.clave !== body?.password) throw new Err(401, 'Correo o contraseña incorrectos.');
  const sid = crypto.randomUUID(); sesiones.set(sid, u.id);
  res.setHeader('Set-Cookie', `JSESSIONID=${sid}; Path=/; HttpOnly; SameSite=Lax`);
  return [200, sesion(u)];
});
const sesion = (u) => ({ id: u.id, nombre: u.nombre, email: u.email, rol: u.rol, area: u.areaId ? area(u.areaId).nombre : null });
ruta('GET', '/api/auth/me', 'todos', ({ u }) => [200, sesion(u)]);
ruta('POST', '/api/auth/logout', 'todos', ({ sid }) => { sesiones.delete(sid); return [204, null]; });
ruta('POST', '/api/auth/cambiar-clave', 'todos', ({ u, body }) => {
  if (body?.actual !== u.clave) throw val({ actual: 'La contraseña actual no es correcta.' });
  if (!/^(?=.*\p{L})(?=.*\d).{8,}$/u.test(body?.nueva ?? '')) throw val({ nueva: 'La contraseña debe tener mínimo 8 caracteres, con letras y números.' });
  u.clave = body.nueva; return [204, null];
});

// ---- analista
ruta('GET', '/api/analista/pendientes', ['analista'], () => [200, casos.filter((c) => c.estado === 'RADICADA' && !c.validada).map(resumen)]);
ruta('GET', '/api/analista/responsables', ['analista'], ({ q }) => [200, usuarios.filter((x) => x.rol === 'responsable' && x.activo && (!q.get('areaId') || x.areaId === Number(q.get('areaId')))).map((x) => ({ id: x.id, nombre: x.nombre, area: area(x.areaId).nombre }))]);
ruta('POST', '/api/analista/pqrs/{r}/validar', ['analista'], ({ p, body, u }) => {
  const c = caso(p.r);
  if (c.estado !== 'RADICADA') throw regla('Solo se validan solicitudes en estado Radicada.');
  if (c.validada) throw regla('La solicitud ya fue validada.');
  const tipo = buscarEn(TIPOS, body?.tipo); if (!tipo) throw val({ tipo: 'Debes clasificar la solicitud como Petición, Queja, Reclamo o Sugerencia.' });
  c.validada = true; c.tipoClasificado = tipo; evento(c, u, 'VALIDADA', `${tipo !== c.tipoOriginal ? `Clasificación: ${c.tipoOriginal} → ${tipo}. ` : `Clasificada como ${tipo}. `}${body?.observaciones ?? ''}`.trim());
  return [200, detalle(c, u)];
});
ruta('POST', '/api/analista/pqrs/{r}/rechazar', ['analista'], ({ p, body, u }) => {
  const c = caso(p.r); const m = String(body?.motivo ?? '').trim();
  if (m.length < 10) throw val({ motivo: 'Indica el motivo del rechazo (mínimo 10 caracteres).' });
  cambioEstado(c, 'RECHAZADA', u); if (c.validada) throw regla('Una solicitud ya validada no puede rechazarse.');
  respuestas.set(c.id, { texto: m }); c.estado = 'RECHAZADA'; evento(c, u, 'RECHAZADA', m); return [200, detalle(c, u)];
});
ruta('POST', '/api/analista/pqrs/{r}/asignar', ['analista'], ({ p, body, u }) => {
  const c = caso(p.r);
  if (!c.validada) throw regla('La solicitud debe estar validada antes de asignarla.');
  const primera = c.estado === 'RADICADA';
  if (!primera && !['ASIGNADA', 'EN_GESTION'].includes(c.estado)) throw regla(`Ya no se puede reasignar: la solicitud está en "${ESTADOS[c.estado]}".`);
  const e = {}; const prio = buscarEn(PRIORIDADES, body?.prioridad);
  if (!body?.areaId) e.areaId = 'Selecciona el área.'; if (!body?.responsableId) e.responsableId = 'Selecciona el responsable.'; if (!prio) e.prioridad = 'La prioridad debe ser Alta, Media o Baja.';
  if (Object.keys(e).length) throw val(e);
  const a = areas.find((x) => x.id === body.areaId && x.activa); if (!a) throw val({ areaId: 'Área no válida.' });
  const r = usuarios.find((x) => x.id === body.responsableId && x.rol === 'responsable' && x.activo); if (!r) throw val({ responsableId: 'El responsable seleccionado no existe.' });
  if (r.areaId !== a.id) throw val({ responsableId: 'El responsable no pertenece al área seleccionada.' });
  const dias = sla.find((s) => s.tipo === c.tipoClasificado && s.prioridad === prio).diasHabiles;
  let limite = sumarHabiles(c.fechaRadicacion.slice(0, 10), dias); if (c.fechaLimite && limite > c.fechaLimite) limite = c.fechaLimite;
  const previo = c.responsableId ? usu(c.responsableId) : null;
  c.areaId = a.id; c.responsableId = r.id; c.prioridad = prio; c.fechaLimite = limite; if (primera) c.estado = 'ASIGNADA';
  evento(c, u, primera ? 'ASIGNADA' : 'REASIGNADA', primera ? `${r.nombre} · ${a.nombre} · prioridad ${prio} · vence ${limite}` : `${previo?.nombre} → ${r.nombre} (${a.nombre})`);
  return [200, detalle(c, u)];
});
const comentar = ({ p, body, u }) => {
  const c = casoDe(p.r, u); const t = String(body?.texto ?? '').trim();
  if (t.length < 3 || t.length > 1000) throw val({ texto: 'El comentario debe tener entre 3 y 1000 caracteres.' });
  if (['CERRADA', 'RECHAZADA'].includes(c.estado)) throw regla('La solicitud ya está cerrada o rechazada.');
  evento(c, u, 'COMENTARIO_INTERNO', t); return [200, detalle(c, u)];
};
ruta('POST', '/api/analista/pqrs/{r}/comentario', ['analista'], comentar);

// ---- responsable
ruta('GET', '/api/responsable/pqrs', ['responsable'], ({ u }) => [200, casos.filter((c) => c.responsableId === u.id).map(resumen)]);
ruta('GET', '/api/responsable/companeros', ['responsable'], ({ u }) => [200, usuarios.filter((x) => x.rol === 'responsable' && x.activo && x.areaId === u.areaId && x.id !== u.id).map((x) => ({ id: x.id, nombre: x.nombre, area: area(x.areaId).nombre }))]);
ruta('GET', '/api/responsable/pqrs/{r}', ['responsable'], ({ p, u }) => [200, detalle(casoDe(p.r, u), u)]);
ruta('POST', '/api/responsable/pqrs/{r}/estado', ['responsable'], ({ p, body, u }) => {
  const c = casoDe(p.r, u);
  const pedido = norm(body?.estado).replace(/_/g, ' ');   // acepta "EN_GESTION" y "En Gestión"
  const nuevo = Object.keys(ESTADOS).find((k) => norm(k.replace('_', ' ')) === pedido || norm(ESTADOS[k]) === pedido); if (!nuevo) throw val({ estado: 'Estado no válido.' });
  const texto = String(body?.respuesta ?? '').trim(); const ya = respuestas.has(c.id);
  if (texto && nuevo !== 'RESPONDIDA') throw regla('La respuesta solo se registra al pasar a Respondida.');
  if (texto && ya) throw regla('La respuesta ya fue registrada y no puede modificarse.');
  if (texto && texto.length < 10) throw val({ respuesta: 'La respuesta debe tener al menos 10 caracteres.' });
  cambioEstado(c, nuevo, u);
  if (['RESPONDIDA', 'CERRADA'].includes(nuevo) && !(ya || texto)) throw regla(`No se puede pasar a ${ESTADOS[nuevo]} sin una respuesta registrada.`);
  const antes = c.estado;
  if (texto) { respuestas.set(c.id, { texto, fecha: ahora() }); evento(c, u, 'RESPUESTA_REGISTRADA', 'Respuesta formal registrada.'); }
  c.estado = nuevo; evento(c, u, 'CAMBIO_ESTADO', `${ESTADOS[antes]} → ${ESTADOS[nuevo]}`); return [200, detalle(c, u)];
});
ruta('POST', '/api/responsable/pqrs/{r}/reasignar', ['responsable'], ({ p, body, u }) => {
  const c = casoDe(p.r, u);
  if (!['ASIGNADA', 'EN_GESTION'].includes(c.estado)) throw regla(`Ya no se puede reasignar: la solicitud está en "${ESTADOS[c.estado]}".`);
  const d = usuarios.find((x) => x.id === body?.responsableId && x.rol === 'responsable' && x.activo); if (!d) throw val({ responsableId: 'El responsable seleccionado no existe.' });
  if (d.id === u.id) throw regla('El caso ya está asignado a ti.');
  if (d.areaId !== c.areaId) throw val({ responsableId: 'Solo puedes reasignar a alguien de tu misma área.' });
  const a = c.responsableId; c.responsableId = d.id; evento(c, u, 'REASIGNADA', `${usu(a).nombre} → ${d.nombre} (${area(d.areaId).nombre})`); return [200, detalle(c, u)];
});
ruta('POST', '/api/responsable/pqrs/{r}/comentario', ['responsable'], comentar);

// ---- seguimiento
ruta('GET', '/api/seguimiento/pqrs', ['analista', 'supervisor', 'admin'], ({ q }) => {
  const e = q.get('estado'); if (e && !Object.keys(ESTADOS).includes(e)) throw val({ estado: 'Estado no válido.' });
  return [200, [...casos].reverse().filter((c) => !e || c.estado === e).map(resumen)];
});
ruta('GET', '/api/seguimiento/pqrs/{r}', ['analista', 'supervisor', 'admin'], ({ p, u }) => [200, detalle(caso(p.r), u)]);
ruta('GET', '/api/seguimiento/areas', ['analista', 'supervisor', 'admin'], () => [200, areas.filter((a) => a.activa).map(({ id, nombre }) => ({ id, nombre }))]);
ruta('GET', '/api/seguimiento/responsables', ['analista', 'supervisor', 'admin'], ({ q }) => [200, usuarios.filter((x) => x.rol === 'responsable' && x.activo && (!q.get('areaId') || x.areaId === Number(q.get('areaId')))).map((x) => ({ id: x.id, nombre: x.nombre, area: area(x.areaId).nombre }))]);
ruta('GET', '/api/adjuntos/{id}', 'todos', ({ p, u, res }) => {
  const a = adjuntos.find((x) => x.id === Number(p.id)); if (!a) throw new Err(404, 'No existe el archivo.');
  const c = casos.find((x) => x.id === a.casoId); if (u.rol === 'responsable' && c.responsableId !== u.id) throw new Err(404, 'No existe el archivo.');
  evento(c, u, 'ADJUNTO_DESCARGADO', a.nombre);
  res.setHeader('Content-Disposition', `attachment; filename*=UTF-8''${encodeURIComponent(a.nombre)}`); return [200, a.datos, a.tipo];
});

// ---- supervisor
const respondidaEn = (c) => respuestas.get(c.id)?.fecha?.slice(0, 10) ?? null;
function cumplimiento(c) {
  if (c.estado === 'RECHAZADA' || !c.fechaLimite) return ['No aplica', 0];
  const r = respondidaEn(c); if (r) return r <= c.fechaLimite ? ['Cumplido', 0] : ['Incumplido', habilesEntre(c.fechaLimite, r)];
  return hoy() > c.fechaLimite ? ['Incumplido', habilesEntre(c.fechaLimite, hoy())] : ['En curso', 0];
}
ruta('GET', '/api/supervisor/dashboard', ['supervisor', 'admin'], () => {
  const cuenta = (claves, f) => claves.map((k) => ({ clave: k, total: casos.filter((c) => f(c) === k).length }));
  const cu = casos.map(cumplimiento).map((x) => x[0]); const ok = cu.filter((x) => x === 'Cumplido').length, mal = cu.filter((x) => x === 'Incumplido').length;
  const resp = casos.filter((c) => respondidaEn(c) && c.estado !== 'RECHAZADA').map((c) => habilesEntre(c.fechaRadicacion.slice(0, 10), respondidaEn(c)));
  const sem = casos.map(semaforo);
  return [200, { total: casos.length, abiertas: sem.filter(Boolean).length, enTiempo: sem.filter((s) => s === 'En tiempo').length, proximasAVencer: sem.filter((s) => s === 'Próximo a vencer').length, vencidas: sem.filter((s) => s === 'Vencido').length,
    cumplidas: ok, incumplidas: mal, porcentajeCumplimiento: ok + mal ? Math.round((ok * 1000) / (ok + mal)) / 10 : null, tiempoPromedioRespuestaDias: resp.length ? Math.round((resp.reduce((a, b) => a + b, 0) * 10) / resp.length) / 10 : null, alertasSinVer: 0,
    porEstado: cuenta(Object.values(ESTADOS), (c) => ESTADOS[c.estado]), porTipo: cuenta(TIPOS, tipoEf), porArea: [...new Set(casos.map((c) => (c.areaId ? area(c.areaId).nombre : 'Sin asignar')))].map((k) => ({ clave: k, total: casos.filter((c) => (c.areaId ? area(c.areaId).nombre : 'Sin asignar') === k).length })) }];
});
ruta('GET', '/api/supervisor/alertas', ['supervisor', 'admin'], () => [200, []]);
ruta('POST', '/api/supervisor/alertas/recalcular', ['supervisor', 'admin'], () => [200, { nuevas: 0 }]);
ruta('POST', '/api/supervisor/alertas/{id}/vista', ['supervisor', 'admin'], () => [204, null]);
function filasReporte(q) {
  const d = q.get('desde'), h = q.get('hasta'); if (d && h && d > h) throw val({ desde: 'La fecha inicial no puede ser posterior a la final.' });
  return casos.filter((c) => (!d || c.fechaRadicacion.slice(0, 10) >= d) && (!h || c.fechaRadicacion.slice(0, 10) <= h) && (!q.get('estado') || c.estado === q.get('estado')) && (!q.get('tipo') || tipoEf(c) === q.get('tipo'))
    && (!q.get('areaId') || c.areaId === Number(q.get('areaId'))) && (!q.get('responsableId') || c.responsableId === Number(q.get('responsableId')))).map((c) => {
    const [cum, dias] = cumplimiento(c);
    return { radicado: c.radicado, tipo: tipoEf(c), estado: ESTADOS[c.estado], area: c.areaId ? area(c.areaId).nombre : '', responsable: c.responsableId ? usu(c.responsableId).nombre : '', prioridad: c.prioridad ?? '',
      fechaRadicacion: c.fechaRadicacion, fechaLimite: c.fechaLimite, fechaRespuesta: respuestas.get(c.id)?.fecha ?? null, cumplimiento: cum, diasRetraso: dias };
  });
}
ruta('GET', '/api/supervisor/reporte', ['supervisor', 'admin'], ({ q }) => [200, filasReporte(q)]);
ruta('GET', '/api/supervisor/reporte.csv', ['supervisor', 'admin'], ({ q, res }) => {
  const f = filasReporte(q); res.setHeader('Content-Disposition', 'attachment; filename="reporte-pqrs.csv"');
  return [200, Buffer.from('\uFEFFRadicado;Tipo;Estado\r\n' + f.map((x) => `${x.radicado};${x.tipo};${x.estado}`).join('\r\n'), 'utf8'), 'text/csv; charset=UTF-8'];
});
ruta('GET', '/api/supervisor/reporte.xlsx', ['supervisor', 'admin'], ({ res }) => { res.setHeader('Content-Disposition', 'attachment; filename="reporte-pqrs.xlsx"'); return [200, Buffer.from('PK\u0003\u0004 (archivo simulado: el backend real genera un .xlsx válido)'), 'application/octet-stream']; });

// ---- admin
const uAdmin = (x) => ({ id: x.id, nombre: x.nombre, email: x.email, rol: x.rol, areaId: x.areaId, area: x.areaId ? area(x.areaId).nombre : null, activo: x.activo });
ruta('GET', '/api/admin/usuarios', ['admin'], () => [200, usuarios.map(uAdmin)]);
ruta('POST', '/api/admin/usuarios', ['admin'], ({ body }) => {
  const e = {}; const email = String(body?.email ?? '').trim().toLowerCase();
  if (!String(body?.nombre ?? '').trim()) e.nombre = 'El nombre es obligatorio.';
  if (!/^\S+@\S+\.\S+$/.test(email)) e.email = 'Correo no válido.';
  const rol = ['admin', 'supervisor', 'analista', 'responsable'].find((r) => r === norm(body?.rol)); if (!rol) e.rol = 'Selecciona un rol válido.';
  if (rol === 'responsable' && !areas.find((a) => a.id === body?.areaId && a.activa)) e.areaId = 'Un responsable debe pertenecer a un área activa.';
  if (!/^(?=.*\p{L})(?=.*\d).{8,}$/u.test(body?.password ?? '')) e.password = 'La contraseña debe tener mínimo 8 caracteres, con letras y números.';
  if (!Object.keys(e).length && usuarios.some((x) => x.email === email)) e.email = 'Ya existe una cuenta con ese correo.';
  if (Object.keys(e).length) throw val(e);
  const u = { id: usuarios.length + 1, nombre: body.nombre.trim(), email, rol, areaId: rol === 'responsable' ? body.areaId : null, activo: true, clave: body.password }; usuarios.push(u); return [201, uAdmin(u)];
});
ruta('PUT', '/api/admin/usuarios/{id}', ['admin'], ({ p, body, u: yo }) => {
  const x = usuarios.find((y) => y.id === Number(p.id)); if (!x) throw new Err(404, 'No existe el usuario.');
  const activo = body?.activo ?? x.activo; const rol = body?.rol ? ['admin', 'supervisor', 'analista', 'responsable'].find((r) => r === norm(body.rol)) : x.rol; if (!rol) throw val({ rol: 'Rol no válido.' });
  if (x.id === yo.id && (rol !== x.rol || !activo)) throw regla('No puedes cambiar tu propio rol ni desactivar tu cuenta.');
  if (x.rol === 'admin' && x.activo && (rol !== 'admin' || !activo) && usuarios.filter((y) => y.rol === 'admin' && y.activo).length <= 1) throw regla('Debe quedar al menos un administrador activo.');
  const areaId = rol === 'responsable' ? (body?.areaId ?? x.areaId) : null; if (rol === 'responsable' && !areas.find((a) => a.id === areaId && a.activa)) throw val({ areaId: 'Un responsable debe pertenecer a un área activa.' });
  Object.assign(x, { nombre: body?.nombre?.trim() || x.nombre, rol, areaId, activo }); return [200, uAdmin(x)];
});
ruta('POST', '/api/admin/usuarios/{id}/clave', ['admin'], ({ p, body }) => {
  const x = usuarios.find((y) => y.id === Number(p.id)); if (!x) throw new Err(404, 'No existe el usuario.');
  if (!/^(?=.*\p{L})(?=.*\d).{8,}$/u.test(body?.nueva ?? '')) throw val({ nueva: 'La contraseña debe tener mínimo 8 caracteres, con letras y números.' }); x.clave = body.nueva; return [204, null];
});
ruta('GET', '/api/admin/areas', ['admin'], () => [200, areas]);
ruta('POST', '/api/admin/areas', ['admin'], ({ body }) => {
  const n = String(body?.nombre ?? '').trim(); if (!n) throw val({ nombre: 'El nombre del área es obligatorio (máximo 100 caracteres).' });
  if (areas.some((a) => a.nombre === n)) throw val({ nombre: 'Ya existe un área con ese nombre.' });
  const a = { id: areas.length + 1, nombre: n, activa: true }; areas.push(a); return [201, a];
});
ruta('PUT', '/api/admin/areas/{id}', ['admin'], ({ p, body }) => {
  const a = areas.find((x) => x.id === Number(p.id)); if (!a) throw new Err(404, 'No existe el área.');
  const activa = body?.activa ?? a.activa; if (!activa && a.activa && usuarios.some((u) => u.rol === 'responsable' && u.activo && u.areaId === a.id)) throw regla('No se puede desactivar: el área tiene responsables activos. Muévelos o desactívalos primero.');
  if (body?.nombre !== undefined) a.nombre = String(body.nombre).trim() || a.nombre; a.activa = activa; return [200, a];
});
ruta('GET', '/api/admin/sla', ['admin'], () => [200, sla]);
ruta('PUT', '/api/admin/sla/{id}', ['admin'], ({ p, body }) => {
  const s = sla.find((x) => x.id === Number(p.id)); if (!s) throw new Err(404, 'No existe ese plazo.');
  if (!Number.isInteger(body?.diasHabiles) || body.diasHabiles < 1 || body.diasHabiles > 90) throw val({ diasHabiles: 'Los días hábiles deben estar entre 1 y 90.' }); s.diasHabiles = body.diasHabiles; return [200, s];
});
ruta('GET', '/api/admin/festivos', ['admin'], () => [200, [...festivos].sort((a, b) => a.fecha.localeCompare(b.fecha))]);
ruta('POST', '/api/admin/festivos', ['admin'], ({ body }) => {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(body?.fecha ?? '') || isNaN(Date.parse(body.fecha))) throw val({ fecha: 'Fecha no válida (use AAAA-MM-DD).' });
  if (!String(body?.descripcion ?? '').trim()) throw val({ descripcion: 'La descripción es obligatoria (máximo 100 caracteres).' });
  let f = festivos.find((x) => x.fecha === body.fecha); if (f) { f.descripcion = body.descripcion.trim(); f.activo = true; } else { f = { fecha: body.fecha, descripcion: body.descripcion.trim(), activo: true }; festivos.push(f); } return [201, f];
});
ruta('PUT', '/api/admin/festivos/{f}', ['admin'], ({ p, body }) => {
  const f = festivos.find((x) => x.fecha === p.f); if (!f) throw new Err(404, 'No existe ese festivo.'); f.activo = body?.activo ?? f.activo; return [200, f];
});

// ------------------------------------------------------------------ servidor
function limitar(clave, max) {
  const t = Date.now(); const d = (ventanas.get(clave) ?? []).filter((x) => t - x < 60_000);
  if (d.length >= max) { ventanas.set(clave, d); return false; } d.push(t); ventanas.set(clave, d); return true;
}
const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://x'); const t0 = Date.now();
  const enviar = (status, cuerpo, tipo) => {
    if (cuerpo === null || status === 204) { res.writeHead(status); return res.end(); }
    if (Buffer.isBuffer(cuerpo)) { res.writeHead(status, { 'Content-Type': tipo ?? 'application/octet-stream', 'X-Content-Type-Options': 'nosniff' }); return res.end(cuerpo); }
    res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' }); res.end(JSON.stringify(cuerpo));
  };
  try {
    if (!url.pathname.startsWith('/api/')) {                                           // ---- frontend estático
      let f = url.pathname === '/' ? '/index.html' : url.pathname; const abs = path.join(STATIC, path.normalize(f));
      if (!abs.startsWith(STATIC) || !fs.existsSync(abs) || fs.statSync(abs).isDirectory()) { res.writeHead(404); return res.end('No encontrado'); }
      res.writeHead(200, { 'Content-Type': MIME[path.extname(abs)] ?? 'application/octet-stream' }); return res.end(fs.readFileSync(abs));
    }
    const ip = req.socket.remoteAddress;
    if ((req.method === 'GET' && url.pathname.startsWith('/api/publico/pqrs/') && !limitar('c' + ip, 30)) || (req.method === 'POST' && url.pathname === '/api/publico/pqrs' && !limitar('r' + ip, 10))
      || (req.method === 'POST' && url.pathname === '/api/auth/login' && !limitar('l' + ip, 10))) throw new Err(429, 'Demasiados intentos. Espera un minuto e inténtalo de nuevo.');

    const r = rutas.find((x) => x.metodo === req.method && x.re.test(url.pathname));
    if (!r) throw new Err(404, 'Ruta no encontrada.');
    const cookie = /JSESSIONID=([^;]+)/.exec(req.headers.cookie ?? '')?.[1]; const u = sesiones.has(cookie) ? usu(sesiones.get(cookie)) : null;
    if (r.roles) {
      if (!u) { res.writeHead(401); return res.end(); }
      if (Array.isArray(r.roles) && !r.roles.includes(u.rol)) { res.writeHead(403); return res.end(); }
    }
    const ctype = req.headers['content-type'] ?? ''; const crudo = Buffer.concat(await req.toArray());
    let body, form;
    if (ctype.includes('multipart/form-data')) form = await new Response(crudo, { headers: { 'content-type': ctype } }).formData();
    else if (crudo.length) { try { body = JSON.parse(crudo.toString('utf8')); } catch { throw new Err(400, 'JSON inválido.'); } }
    const [status, cuerpo, tipo] = await r.fn({ p: r.re.exec(url.pathname).groups ?? {}, q: url.searchParams, body, form, u, sid: cookie, res });
    enviar(status, cuerpo, tipo);
  } catch (e) {
    if (e instanceof Err) enviar(e.status, { error: e.error, campos: e.campos }); else { console.error(e); enviar(500, { error: 'Error interno (servidor simulado).', campos: {} }); }
  } finally { if (url.pathname.startsWith('/api/')) console.log(`${req.method} ${url.pathname}${url.search} → ${res.statusCode} (${Date.now() - t0} ms)`); }
});
server.listen(PORT, () => console.log(`\nSERVIDOR SIMULADO (no es el backend real) en http://localhost:${PORT}\nUsuarios (clave ${CLAVE}): analista@, responsable1@, responsable2@, supervisor@, admin@  → @pqrs.com\nCtrl+C para detener.\n`));
