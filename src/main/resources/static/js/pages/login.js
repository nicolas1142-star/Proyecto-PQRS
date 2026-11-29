import { iniciarSesion, sesionActual } from '../services/authService.js';
import { PANEL_POR_ROL } from '../config.js';
import { pintarBarra } from '../utils/guard.js';

pintarBarra();

const ya = sesionActual();
if (ya) location.href = PANEL_POR_ROL[ya.rol];

const form = document.getElementById('form-login');
const error = form.querySelector('[data-error="general"]');
const boton = form.querySelector('button[type="submit"]');

form.addEventListener('submit', async (e) => {
  e.preventDefault();
  error.textContent = '';
  boton.disabled = true;
  const r = await iniciarSesion(form.elements.email.value, form.elements.password.value);
  boton.disabled = false;
  if (!r.ok) { error.textContent = r.error; return; }
  location.href = PANEL_POR_ROL[r.sesion.rol];
});
