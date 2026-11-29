// El servidor autentica y guarda la sesión; aquí solo hay una copia para pintar la interfaz.
import { SESSION_KEY } from '../config.js';
import { api } from './api.js';

export async function iniciarSesion(email, password) {
  try {
    const sesion = await api.login(email.trim(), password);
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(sesion));
    return { ok: true, sesion };
  } catch (err) {
    return { ok: false, error: err.message };
  }
}

// NO es una medida de seguridad: el servidor valida cada petición.
export function sesionActual() {
  try { return JSON.parse(sessionStorage.getItem(SESSION_KEY)); } catch { return null; }
}

export async function cerrarSesion() {
  try { await api.logout(); } catch { /* si ya expiró, da igual */ }
  sessionStorage.removeItem(SESSION_KEY);
}
