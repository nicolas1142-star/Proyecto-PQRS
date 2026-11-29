import { PANEL_POR_ROL } from '../config.js';
import { sesionActual, cerrarSesion } from '../services/authService.js';
import { el } from './dom.js';

// Comodidad de interfaz (redirige si no hay sesión o el rol no corresponde).
// La seguridad real está en el servidor: aunque alguien edite sessionStorage, la API responde 401/403.
export function protegerPagina(rolesPermitidos) {
  const s = sesionActual();
  if (!s) { location.href = 'login.html'; return null; }
  if (!rolesPermitidos.includes(s.rol)) { location.href = 'index.html'; return null; }
  return s;
}

export function pintarBarra({ inicio = true } = {}) {
  const barra = document.getElementById('barra-sesion');
  if (!barra) return;
  const s = sesionActual();
  const derecha = s
    ? [
        el('span', {}, `${s.nombre} (${s.rol})`),
        el('a', { href: PANEL_POR_ROL[s.rol] }, 'Panel'),
        el('a', { href: 'cuenta.html' }, 'Mi cuenta'),
        el('button', { type: 'button', class: 'btn-link',
          onclick: async () => { await cerrarSesion(); location.href = 'index.html'; } }, 'Cerrar sesión'),
      ]
    : [el('a', { href: 'login.html' }, 'Acceso interno')];   // el ciudadano no necesita cuenta
  barra.replaceChildren(
    inicio ? el('a', { href: 'index.html' }, '← Inicio') : el('span'),
    el('span', { class: 'barra-der' }, ...derecha)
  );
}
