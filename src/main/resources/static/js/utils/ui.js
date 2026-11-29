import { el } from './dom.js';

const aFecha = (v) => new Date(v.length === 10 ? `${v}T00:00:00` : v);
const FECHA = new Intl.DateTimeFormat('es-CO', { dateStyle: 'medium' });
const FECHA_HORA = new Intl.DateTimeFormat('es-CO', { dateStyle: 'medium', timeStyle: 'short' });

export const fecha = (v) => (v ? FECHA.format(aFecha(v)) : '—');
export const fechaHora = (v) => (v ? FECHA_HORA.format(aFecha(v)) : '—');

export const badgeEstado = (codigo, etiqueta) => el('span', { class: `badge badge-${codigo}` }, etiqueta);

const CLASE_SEMAFORO = { 'En tiempo': 'sem-ok', 'Próximo a vencer': 'sem-warn', 'Vencido': 'sem-bad' };
export function badgeSemaforo(texto) {
  if (!texto) return '—';
  return el('span', { class: `badge ${CLASE_SEMAFORO[texto] ?? ''}` }, texto);
}

/** columnas: [{ titulo, valor(fila) }]. Con onFila, cada fila es clicable (y accesible con Enter). */
export function tabla(columnas, filas, { onFila, vacio = 'No hay registros.' } = {}) {
  if (!filas.length) return el('p', { class: 'vacio' }, vacio);
  const thead = el('thead', {}, el('tr', {}, ...columnas.map((c) => el('th', {}, c.titulo))));
  const tbody = el('tbody', {}, ...filas.map((f) => {
    const tr = el('tr', onFila ? { class: 'fila-click', tabindex: '0' } : {},
      ...columnas.map((c) => el('td', {}, c.valor(f) ?? '')));
    if (onFila) {
      tr.addEventListener('click', () => onFila(f));
      tr.addEventListener('keydown', (e) => { if (e.key === 'Enter') onFila(f); });
    }
    return tr;
  }));
  return el('div', { class: 'tabla-wrap' }, el('table', {}, thead, tbody));
}

export function aviso(contenedor, texto, tipo = 'error') {
  contenedor.replaceChildren(texto ? el('p', { class: `alert alert-${tipo}`, role: 'alert' }, texto) : '');
}

/** Un solo texto a partir de un error de la API (campos o mensaje general). */
export function mensajeError(err) {
  const campos = Object.values(err.campos ?? {});
  return campos.length ? campos.join(' ') : err.message;
}

/** Pinta { campo: mensaje } en los <span data-error="campo"> del formulario; lo demás, en "general". */
export function pintarErrores(raiz, campos) {
  raiz.querySelectorAll('[data-error]').forEach((s) => (s.textContent = ''));
  for (const [campo, msg] of Object.entries(campos)) {
    const span = raiz.querySelector(`[data-error="${campo}"]`) ?? raiz.querySelector('[data-error="general"]');
    if (span) span.textContent = msg;
  }
}

export const opcion = (valor, texto, seleccionada = false) =>
  el('option', { value: String(valor), selected: seleccionada }, texto);

/** Pestañas accesibles (role="tab"). items: [[id, texto], ...]. */
export function pestanas(contenedor, items, alCambiar) {
  const botones = items.map(([id, texto]) => el('button', {
    type: 'button', class: 'tab', role: 'tab', 'data-tab': id, 'aria-selected': 'false',
    onclick: () => activar(id),
  }, texto));
  contenedor.replaceChildren(...botones);
  function activar(id) {
    botones.forEach((b) => b.setAttribute('aria-selected', String(b.dataset.tab === id)));
    alCambiar(id);
  }
  activar(items[0][0]);
}
