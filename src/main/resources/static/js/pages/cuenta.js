import { api } from '../services/api.js';
import { protegerPagina, pintarBarra } from '../utils/guard.js';
import { validarClave } from '../utils/validators.js';
import { aviso, mensajeError, pintarErrores } from '../utils/ui.js';

const sesion = protegerPagina(['analista', 'responsable', 'supervisor', 'admin']);
pintarBarra();

if (sesion) {
  document.getElementById('quien').textContent = `${sesion.nombre} · ${sesion.email} · rol: ${sesion.rol}`;
  const form = document.getElementById('form-clave');
  const resultado = document.getElementById('resultado');

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    pintarErrores(form, {});
    aviso(resultado, '');
    const errores = {};
    const errClave = validarClave(form.elements.nueva.value);
    if (errClave) errores.nueva = errClave;
    if (form.elements.nueva.value !== form.elements.nueva2.value) errores.nueva2 = 'Las contraseñas no coinciden.';
    if (!form.elements.actual.value) errores.actual = 'Ingresa tu contraseña actual.';
    if (Object.keys(errores).length) return pintarErrores(form, errores);

    try {
      await api.cambiarClave(form.elements.actual.value, form.elements.nueva.value);
      form.reset();
      aviso(resultado, 'Contraseña actualizada.', 'ok');
    } catch (err) {
      Object.keys(err.campos ?? {}).length ? pintarErrores(form, err.campos) : aviso(resultado, mensajeError(err));
    }
  });
}
