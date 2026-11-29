import { api } from '../services/api.js';
import { protegerPagina, pintarBarra } from '../utils/guard.js';
import { aviso, fecha, fechaHora, mensajeError, opcion, tabla } from '../utils/ui.js';
import { ESTADOS, TIPOS } from '../config.js';

pintarBarra();
if (protegerPagina(['supervisor', 'admin'])) iniciar();

function iniciar() {
  const form = document.getElementById('form-reporte');
  const msg = document.getElementById('aviso');
  const acciones = document.getElementById('acciones-reporte');
  const descargar = document.getElementById('descargar');

  ESTADOS.forEach(([c, e]) => document.getElementById('f-estado').append(opcion(c, e)));
  TIPOS.forEach((t) => document.getElementById('f-tipo').append(opcion(t, t)));
  api.responsablesSeguimiento().then((rs) => rs.forEach((r) => document.getElementById('f-responsable').append(opcion(r.id, `${r.nombre} · ${r.area ?? ''}`))))
    .catch((err) => aviso(msg, mensajeError(err)));
  api.areas().then((as) => as.forEach((a) => document.getElementById('f-area').append(opcion(a.id, a.nombre))))
    .catch((err) => aviso(msg, mensajeError(err)));

  document.getElementById('imprimir').addEventListener('click', () => window.print());

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    aviso(msg, '');
    const filtros = {
      desde: document.getElementById('f-desde').value,
      hasta: document.getElementById('f-hasta').value,
      estado: document.getElementById('f-estado').value,
      tipo: document.getElementById('f-tipo').value,
      areaId: document.getElementById('f-area').value,
      responsableId: document.getElementById('f-responsable').value,
    };
    try {
      const filas = await api.reporte(filtros);
      descargar.href = api.urlReporteCsv(filtros);
      document.getElementById('descargar-xlsx').href = api.urlReporteXlsx(filtros);
      acciones.hidden = false;

      const cuenta = (r) => filas.filter((f) => f.cumplimiento === r).length;
      document.getElementById('resumen').textContent =
        `${filas.length} solicitud(es) · Cumplidas: ${cuenta('Cumplido')} · Incumplidas: ${cuenta('Incumplido')} · En curso: ${cuenta('En curso')}`;
      document.getElementById('tabla').replaceChildren(tabla([
        { titulo: 'Radicado', valor: (f) => f.radicado },
        { titulo: 'Tipo', valor: (f) => f.tipo },
        { titulo: 'Estado', valor: (f) => f.estado },
        { titulo: 'Área', valor: (f) => f.area || '—' },
        { titulo: 'Responsable', valor: (f) => f.responsable || '—' },
        { titulo: 'Radicada', valor: (f) => fechaHora(f.fechaRadicacion) },
        { titulo: 'Límite', valor: (f) => fecha(f.fechaLimite) },
        { titulo: 'Respondida', valor: (f) => fechaHora(f.fechaRespuesta) },
        { titulo: 'Cumplimiento', valor: (f) => f.cumplimiento },
        { titulo: 'Retraso', valor: (f) => String(f.diasRetraso) },
      ], filas, { vacio: 'No hay solicitudes con esos filtros.' }));
    } catch (err) { aviso(msg, mensajeError(err)); }
  });
}
