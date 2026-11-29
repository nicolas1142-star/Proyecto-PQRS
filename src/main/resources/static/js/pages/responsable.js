import { api } from '../services/api.js';
import { protegerPagina, pintarBarra } from '../utils/guard.js';
import { el } from '../utils/dom.js';
import { aviso, badgeEstado, badgeSemaforo, fecha, mensajeError, opcion, tabla } from '../utils/ui.js';
import { renderDetalle } from '../utils/detalle.js';

pintarBarra();
const sesion = protegerPagina(['responsable']);
if (sesion) iniciar(sesion);

function iniciar(sesion) {
  const lista = document.getElementById('lista');
  const msgGlobal = document.getElementById('aviso');
  const panel = document.getElementById('detalle');
  const alertasResp = document.getElementById('alertas-resp');
  document.getElementById('area').textContent = sesion.area ? `Área: ${sesion.area}` : '';

  cargarLista();

  async function cargarLista() {
    try {
      const filas = await api.misCasos();
      // RF-11: aviso en la plataforma al responsable cuando tiene casos vencidos o próximos a vencer
      const vencidos = filas.filter((p) => p.semaforo === 'Vencido').length;
      const proximos = filas.filter((p) => p.semaforo === 'Próximo a vencer').length;
      aviso(alertasResp, vencidos || proximos ? `Atención: tienes ${vencidos} caso(s) vencido(s) y ${proximos} próximo(s) a vencer.` : '');
      lista.replaceChildren(tabla([
        { titulo: 'Radicado', valor: (p) => p.radicado },
        { titulo: 'Tipo', valor: (p) => p.tipoClasificado ?? p.tipoOriginal },
        { titulo: 'Prioridad', valor: (p) => p.prioridad ?? '—' },
        { titulo: 'Estado', valor: (p) => badgeEstado(p.estadoCodigo, p.estado) },
        { titulo: 'Vence', valor: (p) => fecha(p.fechaLimite) },
        { titulo: 'Plazo', valor: (p) => badgeSemaforo(p.semaforo) },
      ], filas, { onFila: (p) => abrir(p.radicado), vacio: 'No tienes casos asignados.' }));
    } catch (err) { aviso(lista, mensajeError(err)); }
  }

  async function abrir(radicado) {
    try { mostrar(await api.detalleMio(radicado)); } catch (err) { aviso(msgGlobal, mensajeError(err)); }
  }

  function mostrar(d) {
    panel.hidden = false;
    panel.replaceChildren(renderDetalle(d, acciones(d)));
    panel.scrollIntoView?.({ behavior: 'smooth', block: 'start' });
  }

  async function ejecutar(msg, accion, textoOk) {
    try {
      mostrar(await accion());
      aviso(msgGlobal, textoOk, 'ok');
      await cargarLista();
    } catch (err) { aviso(msg, mensajeError(err)); }
  }

  /** Los botones salen de `siguientesEstados`, que calcula el servidor con la máquina de estados. */
  function acciones(d) {
    const r = d.resumen;
    const nodos = d.siguientesEstados.map((s) => (s.valor === 'RESPONDIDA' ? formResponder(r, s) : botonEstado(r, s)));
    if (['ASIGNADA', 'EN_GESTION'].includes(r.estadoCodigo)) nodos.push(formReasignar(r));
    if (!['CERRADA', 'RECHAZADA'].includes(r.estadoCodigo)) nodos.push(formComentario(r));
    return nodos;
  }

  function botonEstado(r, s) {
    const msg = el('div', {});
    const f = el('form', { class: 'form-accion', 'data-accion': s.valor }, el('h3', {}, `Pasar a «${s.etiqueta}»`), msg,
      el('button', { type: 'submit' }, s.etiqueta));
    f.addEventListener('submit', (e) => {
      e.preventDefault();
      ejecutar(msg, () => api.cambiarEstado(r.radicado, s.valor), `Estado actualizado: ${s.etiqueta}.`);
    });
    return f;
  }

  function formResponder(r, s) {
    const texto = el('textarea', { rows: '4', 'aria-label': 'Respuesta al solicitante' });
    const msg = el('div', {});
    const f = el('form', { class: 'form-accion', 'data-accion': 'responder' },
      el('h3', {}, 'Responder al solicitante'),
      el('p', { class: 'panel-ayuda' }, 'La respuesta se guarda de forma permanente y no podrá modificarse.'),
      texto, msg, el('button', { type: 'submit' }, 'Registrar respuesta'));
    f.addEventListener('submit', (e) => {
      e.preventDefault();
      if (!texto.value.trim()) return aviso(msg, 'Escribe la respuesta para el solicitante.');
      ejecutar(msg, () => api.cambiarEstado(r.radicado, s.valor, texto.value), 'Respuesta registrada.');
    });
    return f;
  }

  /** RNF-15: reasignar a un compañero de la misma área. Al hacerlo el caso deja de ser mío. */
  function formReasignar(r) {
    const sel = el('select', { 'aria-label': 'Compañero' }, opcion('', 'Selecciona un compañero…'));
    const msg = el('div', {});
    api.companeros().then((cs) => {
      cs.forEach((c) => sel.append(opcion(c.id, c.nombre)));
      if (!cs.length) aviso(msg, 'No hay otros responsables activos en tu área.');
    }).catch((err) => aviso(msg, mensajeError(err)));
    const f = el('form', { class: 'form-accion', 'data-accion': 'reasignar' },
      el('h3', {}, 'Reasignar a un compañero de mi área'), sel, msg,
      el('button', { type: 'submit', class: 'btn-secundario' }, 'Reasignar'));
    f.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (!sel.value) return aviso(msg, 'Selecciona a un compañero.');
      try {
        await api.reasignar(r.radicado, Number(sel.value));
        panel.hidden = true;
        panel.replaceChildren();
        aviso(msgGlobal, 'Caso reasignado. Ya no aparece en tu lista.', 'ok');
        await cargarLista();
      } catch (err) { aviso(msg, mensajeError(err)); }
    });
    return f;
  }

  function formComentario(r) {
    const texto = el('textarea', { rows: '2', 'aria-label': 'Comentario interno' });
    const msg = el('div', {});
    const f = el('form', { class: 'form-accion', 'data-accion': 'comentar' },
      el('h3', {}, 'Comentario interno'), texto, msg,
      el('button', { type: 'submit', class: 'btn-secundario' }, 'Agregar comentario'));
    f.addEventListener('submit', (e) => {
      e.preventDefault();
      ejecutar(msg, () => api.comentarResponsable(r.radicado, texto.value), 'Comentario agregado.');
    });
    return f;
  }
}
