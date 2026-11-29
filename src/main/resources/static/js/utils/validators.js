import { TIPOS, ARCHIVOS } from '../config.js';

export const RADICADO_REGEX = /^PQRS-\d{4}-\d{6}$/;
export const validarRadicado = (radicado) => RADICADO_REGEX.test(radicado);

// Validación rápida en el navegador. La que cuenta es la del servidor.
export function validarPqrs({ tipo, nombre, email, descripcion }) {
  const errores = {};
  if (!TIPOS.includes(tipo)) errores.tipo = 'Selecciona un tipo válido.';
  if (!nombre?.trim()) errores.nombre = 'El nombre es obligatorio.';
  if (!/^\S+@\S+\.\S+$/.test(email ?? '')) errores.email = 'Correo no válido.';
  if ((descripcion ?? '').trim().length < 20) errores.descripcion = 'Describe tu solicitud (mínimo 20 caracteres).';
  return errores;
}

export function validarArchivos(files) {
  if (files.length === 0) return 'Debes adjuntar al menos un archivo como evidencia.';
  if (files.length > ARCHIVOS.maxCantidad) return `Máximo ${ARCHIVOS.maxCantidad} archivos.`;
  for (const f of files) {
    if (!ARCHIVOS.tiposPermitidos.includes(f.type)) return `"${f.name}": solo se permite JPG, PNG o PDF.`;
    if (f.size > ARCHIVOS.maxBytes) return `"${f.name}" supera los 5 MB.`;
  }
  return null;
}

// Misma política que el servidor (ValidadorClave): mínimo 8, letras y números.
export function validarClave(clave) {
  if ((clave ?? '').length < 8) return 'La contraseña debe tener mínimo 8 caracteres.';
  if (!/\p{L}/u.test(clave) || !/\d/.test(clave)) return 'La contraseña debe tener letras y números.';
  return null;
}
