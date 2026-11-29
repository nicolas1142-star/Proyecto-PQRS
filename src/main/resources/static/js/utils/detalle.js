import { api } from '../services/api.js';
import { el } from './dom.js';
import { badgeEstado, badgeSemaforo, fecha, fechaHora, tabla } from './ui.js';

const ACCIONES = {
  RADICADA: 'Radicada', VALIDADA: 'Validada', RECHAZADA: 'Rechazada', ASIGNADA: 'Asignada', REASIGNADA: 'Reasignada',
  CAMBIO_PRIORIDAD: 'Cambio de prioridad', CAMBIO_ESTADO: 'Cambio de estado', RESPUESTA_REGISTRADA: 'Respuesta registrada',
  COMENTARIO_INTERNO: 'Comentario interno', ADJUNTO_DESCARGADO: 'Adjunto descargado',
};
const kb = (b) => `${Math.max(1, Math.round(b / 1024))} KB`;
const dato = (t, v) => [el('dt', {}, t), el('dd', {}, v ?? '—')];

/** Ficha completa de un caso. `acciones` son los formularios que añade cada panel según el rol. */
export function renderDetalle(d, acciones = []) {
  const r = d.resumen;
  return el('div', { class: 'detalle' },
    el('h2', {}, r.radicado, badgeEstado(r.estadoCodigo, r.estado), badgeSemaforo(r.semaforo)),
    el('dl', { class: 'datos' },
      ...dato('Solicitante', `${d.nombreSolicitante} · ${d.emailSolicitante}`),
      ...dato('Radicada', fechaHora(r.fechaRadicacion)),
      ...dato('Tipo (original → clasificado)', r.tipoClasificado && r.tipoClasificado !== r.tipoOriginal
        ? `${r.tipoOriginal} → ${r.tipoClasificado}` : (r.tipoClasificado ?? r.tipoOriginal)),
      ...dato('Prioridad', r.prioridad),
      ...dato('Área / responsable', r.area ? `${r.area} · ${r.responsable}` : null),
      ...dato('Fecha límite', fecha(r.fechaLimite))),
    el('h3', {}, 'Descripción'),
    el('p', { class: 'texto-largo' }, d.descripcion),
    el('h3', {}, 'Evidencia'),
    d.adjuntos.length
      ? el('ul', {}, ...d.adjuntos.map((a) => el('li', {},
          el('a', { href: api.urlAdjunto(a.id), target: '_blank', rel: 'noopener' }, a.nombre), ` (${kb(a.tamanoBytes)})`)))
      : el('p', { class: 'vacio' }, 'Sin adjuntos.'),
    d.respuesta ? [el('h3', {}, 'Respuesta al solicitante'), el('p', { class: 'respuesta' }, d.respuesta)] : null,
    el('h3', {}, 'Historial'),
    tabla([
      { titulo: 'Fecha', valor: (e) => fechaHora(e.fecha) },
      { titulo: 'Usuario', valor: (e) => `${e.usuario} (${e.rol})` },
      { titulo: 'Acción', valor: (e) => ACCIONES[e.accion] ?? e.accion },
      { titulo: 'Detalle', valor: (e) => e.detalle },
    ], d.historial, { vacio: 'Sin eventos.' }),
    ...acciones);
}
