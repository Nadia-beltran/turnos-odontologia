// Formulario de paciente (C-13): alta (POST /api/pacientes) o edición de contacto (PUT /api/pacientes/{id}).
// Lo usan la sección Pacientes y el modal de nuevo turno.
import { api, ApiError } from '../../../shared/api';
import { el } from '../../../shared/dom';
import { alEnviar, alerta, campo, enfocarPrimerError, erroresDeApi, marcarError, mensajeDe, validarRequeridos, type Campo } from '../../../shared/form';
import type { Paciente } from '../agenda/tipos';

export interface OpcionesFormulario {
  /** Con paciente es edición de contacto: el DNI se muestra pero no cambia. */
  paciente?: Paciente;
  textoBoton: string;
  alGuardar: (p: Paciente) => void;
  alCancelar?: () => void;
}

export function formularioPaciente(o: OpcionesFormulario): HTMLFormElement {
  const p = o.paciente;
  const dni = campo({ name: 'dni', label: 'DNI', maxlength: 20, attrs: { inputmode: 'numeric' }, hint: 'Con o sin puntos.' });
  const nombre = campo({ name: 'nombre', label: 'Nombre', maxlength: 80, autocomplete: 'off' });
  const apellido = campo({ name: 'apellido', label: 'Apellido', maxlength: 80, autocomplete: 'off' });
  const email = campo({ name: 'email', label: 'Email', type: 'email', maxlength: 254, autocomplete: 'off', hint: 'Le llegan la confirmación y el link para gestionar el turno.' });
  const telefono = campo({ name: 'telefono', label: 'Teléfono', type: 'tel', maxlength: 30, autocomplete: 'off' });
  const nacimiento = campo({ name: 'fechaNacimiento', label: 'Fecha de nacimiento (opcional)', type: 'date' });

  if (p) {
    dni.input.value = p.dni;
    dni.input.readOnly = true;
    dni.input.setAttribute('aria-readonly', 'true');
    dni.wrap.querySelector('.hint')?.replaceChildren('El DNI no se puede cambiar.');
    nombre.input.value = p.nombre;
    apellido.input.value = p.apellido;
    email.input.value = p.email;
    telefono.input.value = p.telefono;
    nacimiento.input.value = p.fechaNacimiento ?? '';
  }

  const aviso = el('div');
  const boton = el('button', { attrs: { class: 'btn btn--primary', type: 'submit' }, text: o.textoBoton });
  const cancelar = o.alCancelar
    ? el('button', { attrs: { class: 'btn btn--secondary', type: 'button' }, text: 'Cancelar', on: { click: o.alCancelar } })
    : null;
  const form = el(
    'form',
    { attrs: { class: 'form-paciente' } },
    el('div', { attrs: { class: 'form-grid form-grid--2' } }, dni.wrap, telefono.wrap, nombre.wrap, apellido.wrap, email.wrap, nacimiento.wrap),
    aviso,
    el('div', { attrs: { class: 'form-actions' } }, boton, cancelar),
  );

  const requeridos: Campo[] = p ? [nombre, apellido, email, telefono] : [dni, nombre, apellido, email, telefono];
  const porNombre: Record<string, Campo> = { dni, nombre, apellido, email, telefono, fechaNacimiento: nacimiento };

  alEnviar(form, boton, 'Guardando…', async () => {
    aviso.replaceChildren();
    if (!p) marcarError(dni, null);
    validarRequeridos(requeridos);
    if (email.input.value.trim() && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.input.value.trim())) {
      marcarError(email, 'Revisá el email: falta la @ o el dominio.');
    }
    if (enfocarPrimerError(requeridos)) return;
    // fechaNacimiento y dni se leen al enviar: alEnviar deja los inputs de solo lectura mientras tanto.
    const body = {
      nombre: nombre.input.value.trim(),
      apellido: apellido.input.value.trim(),
      email: email.input.value.trim(),
      telefono: telefono.input.value.trim(),
      fechaNacimiento: nacimiento.input.value || null,
    };
    try {
      const guardado = p
        ? await api<Paciente>(`/api/pacientes/${p.id}`, { method: 'PUT', body })
        : await api<Paciente>('/api/pacientes', { method: 'POST', body: { dni: dni.input.value.trim(), ...body } });
      o.alGuardar(guardado);
    } catch (e) {
      if (e instanceof ApiError && e.status === 400 && e.errors.length > 0 && erroresDeApi(porNombre, e)) return;
      // Sin errores por campo, un 400 del alta es el DNI mal formado (DniInvalidoException) y un 409 es el DNI repetido.
      if (!p && e instanceof ApiError && (e.status === 400 || e.status === 409)) {
        marcarError(dni, e.detail);
        dni.input.focus();
        return;
      }
      aviso.append(alerta('danger', 'No pudimos guardar el paciente', mensajeDe(e)));
    }
  });
  return form;
}
