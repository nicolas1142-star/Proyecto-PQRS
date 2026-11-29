import { api } from '../services/api.js';
import { protegerPagina, pintarBarra } from '../utils/guard.js';
import { el } from '../utils/dom.js';
import { aviso, fecha, mensajeError, tabla } from '../utils/ui.js';

pintarBarra();
if (protegerPagina(['supervisor', 'admin'])) iniciar();

function iniciar() {
  const tarjetas = document.getElementById('tarjetas');
  const barras = document.getElementById('barras');
  const alertas = document.getElementById('alertas');
  const msg = document.getElementById('aviso');
  const soloAbiertas = document.getElementById('solo-abiertas');
  const ABIERTAS = ['Asignada', 'En Gestión'];
  let todas = [];

  soloAbiertas.addEventListener('change', pintarAlertas);
  document.getElementById('recalcular').addEventListener('click', async () => {
    try {
      const { nuevas } = await api.recalcularAlertas();
      aviso(msg, nuevas ? `Se generaron ${nuevas} alerta(s) nueva(s).` : 'No hay alertas nuevas.', 'ok');
      await cargar();
    } catch (err) { aviso(msg, mensajeError(err)); }
  });
  cargar();

  async function cargar() {
    try {
      const [d, a] = await Promise.all([api.dashboard(), api.alertas()]);
      pintarResumen(d);
      todas = a;
      pintarAlertas();
    } catch (err) { aviso(msg, mensajeError(err)); }
  }

  function pintarResumen(d) {
    const t = (num, etq, clase = '') => el('div', { class: `tarjeta ${clase}` },
      el('div', { class: 'num' }, String(num)), el('div', { class: 'etq' }, etq));
    tarjetas.replaceChildren(
      t(d.total, 'Solicitudes'),
      t(d.abiertas, 'Abiertas'),
      t(d.enTiempo, 'En tiempo'),
      t(d.proximasAVencer, 'Próximas a vencer'),
      t(d.vencidas, 'Vencidas', d.vencidas ? 'alerta' : ''),
      t(d.porcentajeCumplimiento == null ? 'n/d' : `${d.porcentajeCumplimiento}%`, 'Cumplimiento del plazo'),
      t(d.tiempoPromedioRespuestaDias == null ? 'n/d' : `${d.tiempoPromedioRespuestaDias} d`, 'Tiempo promedio de respuesta (días hábiles)'),
      t(d.alertasSinVer, 'Alertas sin ver', d.alertasSinVer ? 'alerta' : ''));
    barras.replaceChildren(grafico('Por estado', d.porEstado), grafico('Por tipo', d.porTipo), grafico('Por área', d.porArea));
  }

  function grafico(titulo, datos) {
    const max = Math.max(1, ...datos.map((x) => x.total));
    return el('div', { class: 'card' }, el('h3', {}, titulo),
      ...datos.map((x) => el('div', { class: 'barra-fila' },
        el('span', {}, x.clave),
        el('div', { class: 'pista' }, el('div', { class: 'relleno', style: `width:${Math.round((x.total / max) * 100)}%` })),
        el('span', {}, String(x.total)))));
  }

  function pintarAlertas() {
    const filas = todas.filter((a) => !soloAbiertas.checked || ABIERTAS.includes(a.estado));
    alertas.replaceChildren(tabla([
      { titulo: 'Radicado', valor: (a) => a.radicado },
      { titulo: 'Alerta', valor: (a) => el('span', { class: `badge ${a.tipo === 'Vencida' ? 'sem-bad' : 'sem-warn'}` }, a.tipo) },
      { titulo: 'Estado', valor: (a) => a.estado },
      { titulo: 'Área / responsable', valor: (a) => (a.area ? `${a.area} · ${a.responsable}` : '—') },
      { titulo: 'Vence', valor: (a) => fecha(a.fechaLimite) },
      { titulo: 'Retraso (días háb.)', valor: (a) => String(a.diasRetraso) },
      { titulo: '', valor: (a) => (a.vista ? 'Vista' : el('button', { type: 'button', class: 'btn-chico btn-secundario',
          onclick: async () => { try { await api.alertaVista(a.id); await cargar(); } catch (err) { aviso(msg, mensajeError(err)); } } }, 'Marcar vista')) },
    ], filas, { vacio: 'No hay alertas.' }));
  }
}
