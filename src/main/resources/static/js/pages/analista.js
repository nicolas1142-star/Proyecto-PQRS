import { api } from '../services/api.js';
import { protegerPagina, pintarBarra } from '../utils/guard.js';
import { el } from '../utils/dom.js';
import { aviso, badgeEstado, badgeSemaforo, fecha, mensajeError, opcion, tabla } from '../utils/ui.js';
import { renderDetalle } from '../utils/detalle.js';
import { PRIORIDADES, TIPOS } from '../config.js';

pintarBarra();
if (protegerPagina(['analista'])) iniciar();

function iniciar() {
  const filtro = document.getElementById('filtro');
  const lista = document.getElementById('lista');
  const msgGlobal = document.getElementById('aviso');
  const panel = document.getElementById('detalle');

  filtro.addEventListener('change', cargarLista);
  cargarLista();

  async function cargarLista() {
    try {
      let filas;
      switch (filtro.value) {
        case 'pendientes': filas = await api.pendientes(); break;
        case 'porAsignar': filas = (await api.listar('RADICADA')).filter((p) => p.validada); break;
        case 'asignadas': filas = [...await api.listar('ASIGNADA'), ...await api.listar('EN_GESTION')]; break;
        case 'rechazadas': filas = await api.listar('RECHAZADA'); break;
        default: filas = await api.listar();
      }
      lista.replaceChildren(tabla([
        { titulo: 'Radicado', valor: (p) => p.radicado },
        { titulo: 'Tipo', valor: (p) => p.tipoClasificado ?? p.tipoOriginal },
        { titulo: 'Estado', valor: (p) => badgeEstado(p.estadoCodigo, p.estado) },
        { titulo: 'Radicada', valor: (p) => fecha(p.fechaRadicacion) },
        { titulo: 'Responsable', valor: (p) => p.responsable ?? '—' },
      ], filas, { onFila: (p) => abrir(p.radicado), vacio: 'No hay solicitudes en esta vista.' }));
    } catch (err) { aviso(lista, mensajeError(err)); }
  }

  async function abrir(radicado) {
    try { mostrar(await api.detalle(radicado)); } catch (err) { aviso(msgGlobal, mensajeError(err)); }
  }

  function mostrar(d) {
    panel.hidden = false;
    panel.replaceChildren(renderDetalle(d, acciones(d)));
    panel.scrollIntoView?.({ behavior: 'smooth', block: 'start' });
  }

  /** Ejecuta una acción de gestión; si sale bien, refresca la ficha y la lista. */
  async function ejecutar(msg, accion, textoOk) {
    try {
      const d = await accion();
      mostrar(d);
      aviso(msgGlobal, textoOk, 'ok');
      await cargarLista();
    } catch (err) { aviso(msg, mensajeError(err)); }
  }

  function acciones(d) {
    const r = d.resumen;
    const nodos = [];
    if (r.estadoCodigo === 'RADICADA' && !r.validada) nodos.push(formValidar(r), formRechazar(r));
    if ((r.estadoCodigo === 'RADICADA' && r.validada) || ['ASIGNADA', 'EN_GESTION'].includes(r.estadoCodigo)) nodos.push(formAsignar(r));
    if (!['CERRADA', 'RECHAZADA'].includes(r.estadoCodigo)) nodos.push(formComentario(r));
    return nodos;
  }

  function formValidar(r) {
    const tipo = el('select', { 'aria-label': 'Tipo' }, ...TIPOS.map((t) => opcion(t, t, t === r.tipoOriginal)));
    const obs = el('textarea', { rows: '2', 'aria-label': 'Observaciones' });
    const msg = el('div', {});
    const f = el('form', { class: 'form-accion', 'data-accion': 'validar' },
      el('h3', {}, 'Validar y clasificar'),
      el('label', {}, 'Tipo de solicitud'), tipo,
      el('label', {}, 'Observaciones (opcional)'), obs, msg,
      el('button', { type: 'submit' }, 'Validar'));
    f.addEventListener('submit', (e) => {
      e.preventDefault();
      ejecutar(msg, () => api.validar(r.radicado, tipo.value, obs.value), 'Solicitud validada.');
    });
    return f;
  }

  function formRechazar(r) {
    const motivo = el('textarea', { rows: '2', 'aria-label': 'Motivo del rechazo' });
    const msg = el('div', {});
    const f = el('form', { class: 'form-accion', 'data-accion': 'rechazar' },
      el('h3', {}, 'Rechazar (solicitud incompleta)'),
      el('p', { class: 'panel-ayuda' }, 'El rechazo es definitivo y el solicitante verá el motivo en la consulta pública.'),
      el('label', {}, 'Motivo'), motivo, msg,
      el('button', { type: 'submit', class: 'btn-peligro' }, 'Rechazar'));
    f.addEventListener('submit', (e) => {
      e.preventDefault();
      ejecutar(msg, () => api.rechazar(r.radicado, motivo.value), 'Solicitud rechazada.');
    });
    return f;
  }

  function formAsignar(r) {
    const reasignando = r.estadoCodigo !== 'RADICADA';
    const area = el('select', { 'aria-label': 'Área' }, opcion('', 'Selecciona un área…'));
    const resp = el('select', { 'aria-label': 'Responsable' }, opcion('', 'Selecciona un responsable…'));
    const prio = el('select', { 'aria-label': 'Prioridad' }, ...PRIORIDADES.map((p) => opcion(p, p, p === r.prioridad)));
    const msg = el('div', {});

    api.areas().then((as) => as.forEach((a) => area.append(opcion(a.id, a.nombre))))
      .catch((err) => aviso(msg, mensajeError(err)));
    area.addEventListener('change', async () => {
      resp.replaceChildren(opcion('', 'Selecciona un responsable…'));
      if (!area.value) return;
      try { (await api.responsables(area.value)).forEach((u) => resp.append(opcion(u.id, u.nombre))); }
      catch (err) { aviso(msg, mensajeError(err)); }
    });

    const f = el('form', { class: 'form-accion', 'data-accion': 'asignar' },
      el('h3', {}, reasignando ? 'Reasignar' : 'Asignar'),
      reasignando ? el('p', { class: 'panel-ayuda' }, 'El plazo ya calculado no se amplía al reasignar.') : null,
      el('label', {}, 'Área'), area,
      el('label', {}, 'Responsable'), resp,
      el('label', {}, 'Prioridad'), prio, msg,
      el('button', { type: 'submit' }, reasignando ? 'Reasignar' : 'Asignar'));
    f.addEventListener('submit', (e) => {
      e.preventDefault();
      if (!area.value || !resp.value) return aviso(msg, 'Selecciona el área y el responsable.');
      ejecutar(msg, () => api.asignar(r.radicado, Number(area.value), Number(resp.value), prio.value),
        reasignando ? 'Solicitud reasignada.' : 'Solicitud asignada.');
    });
    return f;
  }

  function formComentario(r) {
    const texto = el('textarea', { rows: '2', 'aria-label': 'Comentario interno' });
    const msg = el('div', {});
    const f = el('form', { class: 'form-accion', 'data-accion': 'comentar' },
      el('h3', {}, 'Comentario interno'),
      el('p', { class: 'panel-ayuda' }, 'Solo lo ve el personal; el ciudadano no.'),
      texto, msg, el('button', { type: 'submit', class: 'btn-secundario' }, 'Agregar comentario'));
    f.addEventListener('submit', (e) => {
      e.preventDefault();
      ejecutar(msg, () => api.comentarAnalista(r.radicado, texto.value), 'Comentario agregado.');
    });
    return f;
  }
}
