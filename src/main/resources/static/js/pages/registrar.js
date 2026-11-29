import { api } from '../services/api.js';
import { validarPqrs, validarArchivos } from '../utils/validators.js';
import { pintarBarra } from '../utils/guard.js';
import { pintarErrores } from '../utils/ui.js';

pintarBarra();   // página PÚBLICA: sin login, sin crear cuenta

const form = document.getElementById('form-registro');
const exito = document.getElementById('exito');
const boton = form.querySelector('button[type="submit"]');

form.addEventListener('submit', async (e) => {
  e.preventDefault();
  pintarErrores(form, {});

  // 1) Validación rápida en el navegador (mejor experiencia)...
  const datos = Object.fromEntries(['tipo', 'nombre', 'email', 'descripcion'].map((k) => [k, form.elements[k].value]));
  const archivos = [...form.elements.evidencia.files];
  const errores = validarPqrs(datos);
  if (!form.elements.autorizacion.checked) errores.autorizacion = 'Debes autorizar el tratamiento de tus datos personales para continuar.';
  const errorArchivos = validarArchivos(archivos);
  if (errorArchivos) errores.evidencia = errorArchivos;
  if (Object.keys(errores).length) return pintarErrores(form, errores);

  // 2) ...pero la validación que cuenta es la del servidor.
  const cuerpo = new FormData();
  for (const [k, v] of Object.entries(datos)) cuerpo.append(k, v);
  cuerpo.append('autorizacion', 'true');
  archivos.forEach((f) => cuerpo.append('evidencia', f));

  boton.disabled = true;
  try {
    const { radicado } = await api.radicar(cuerpo);
    form.hidden = true;
    exito.hidden = false;
    exito.querySelector('.radicado-num').textContent = radicado;
  } catch (err) {
    pintarErrores(form, Object.keys(err.campos ?? {}).length ? err.campos : { general: err.message });
  } finally {
    boton.disabled = false;
  }
});
