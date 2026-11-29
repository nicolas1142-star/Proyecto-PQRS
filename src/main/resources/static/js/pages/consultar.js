import { api } from '../services/api.js';
import { normalizarRadicado } from '../utils/radicado.js';
import { validarRadicado } from '../utils/validators.js';
import { pintarBarra } from '../utils/guard.js';
import { el } from '../utils/dom.js';
import { fechaHora } from '../utils/ui.js';

pintarBarra();
const form = document.getElementById('form-consulta');
const resultado = document.getElementById('resultado');

form.addEventListener('submit', async (e) => {
  e.preventDefault();
  const valor = normalizarRadicado(document.getElementById('radicado').value);
  if (!validarRadicado(valor)) return mostrarError('El formato del radicado no es válido. Ejemplo: PQRS-2026-000001');
  try {
    mostrarResultado(await api.consultar(valor));
  } catch (err) {
    // 404, 400 y 429 (demasiados intentos) traen su propio mensaje desde el servidor
    mostrarError(err.status === 0 || err.status >= 500
      ? 'No se pudo consultar. Inténtalo de nuevo en unos minutos.'
      : err.campos?.radicado ?? err.message);
  }
});

const linea = (etiqueta, valor) => el('p', {}, el('strong', {}, `${etiqueta}: `), valor);

function mostrarResultado(p) {
  resultado.replaceChildren(el('article', { class: 'card' },
    el('h2', {}, p.radicado),
    linea('Nombre', p.nombre),
    linea('Tipo', p.tipo),
    linea('Estado', p.estado),
    linea('Fecha de registro', fechaHora(p.fechaRegistro)),
    p.respuesta
      ? el('div', {}, el('p', {}, el('strong', {}, 'Respuesta:')), el('p', { class: 'respuesta' }, p.respuesta))
      : el('p', {}, 'Aún no hay una respuesta disponible.')));
}

function mostrarError(mensaje) {
  resultado.replaceChildren(el('p', { class: 'alert alert-error', role: 'alert' }, mensaje));
}
