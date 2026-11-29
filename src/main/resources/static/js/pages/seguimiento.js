import { api } from '../services/api.js';
import { protegerPagina, pintarBarra } from '../utils/guard.js';
import { aviso, badgeEstado, badgeSemaforo, fecha, mensajeError, opcion, tabla } from '../utils/ui.js';
import { renderDetalle } from '../utils/detalle.js';
import { ESTADOS } from '../config.js';

pintarBarra();
if (protegerPagina(['analista', 'supervisor', 'admin'])) {
  const filtro = document.getElementById('filtro');
  const lista = document.getElementById('lista');
  const panel = document.getElementById('detalle');
  ESTADOS.forEach(([codigo, etiqueta]) => filtro.append(opcion(codigo, etiqueta)));
  filtro.addEventListener('change', cargar);
  cargar();

  async function cargar() {
    try {
      const filas = await api.listar(filtro.value);
      lista.replaceChildren(tabla([
        { titulo: 'Radicado', valor: (p) => p.radicado },
        { titulo: 'Tipo', valor: (p) => p.tipoClasificado ?? p.tipoOriginal },
        { titulo: 'Estado', valor: (p) => badgeEstado(p.estadoCodigo, p.estado) },
        { titulo: 'Prioridad', valor: (p) => p.prioridad ?? '—' },
        { titulo: 'Área / responsable', valor: (p) => (p.area ? `${p.area} · ${p.responsable}` : '—') },
        { titulo: 'Vence', valor: (p) => fecha(p.fechaLimite) },
        { titulo: 'Plazo', valor: (p) => badgeSemaforo(p.semaforo) },
      ], filas, { onFila: abrir, vacio: 'No hay solicitudes con ese estado.' }));
    } catch (err) { aviso(lista, mensajeError(err)); }
  }

  async function abrir(p) {
    try {
      panel.hidden = false;
      panel.replaceChildren(renderDetalle(await api.detalle(p.radicado)));   // solo lectura: sin acciones
    } catch (err) { aviso(lista, mensajeError(err)); }
  }
}
