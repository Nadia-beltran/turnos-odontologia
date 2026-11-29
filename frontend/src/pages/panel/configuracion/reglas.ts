// Pestaña "Reglas" (spec clinic-settings-pages: reglas de reserva y recordatorio; RN-NO-02).
import { ApiError } from '../../../shared/api';
import { el } from '../../../shared/dom';
import { alEnviar, alerta, campo, enfocarPrimerError, erroresDeApi, marcarError, mensajeDe, type Campo } from '../../../shared/form';
import { botonEnviar, cargable, datosLectura, tarjeta, zonaAviso, type Consultorio, type Contexto, type ReglasConsultorio } from './comun';

type Clave = keyof ReglasConsultorio;

// Mismos topes que el CHECK de V6 y la Bean Validation de C-08.
const REGLAS: Record<Clave, { label: string; min: number; max: number; unidad: string; hint: string }> = {
  anticipacionMinimaReservaMin: {
    label: 'Anticipación mínima (minutos)',
    min: 0,
    max: 10080,
    unidad: 'minutos',
    hint: 'Nadie puede reservar online con menos tiempo que esto. De 0 a 10080 (7 días).',
  },
  horizonteReservaDias: {
    label: 'Horizonte de reserva (días)',
    min: 1,
    max: 365,
    unidad: 'días',
    hint: 'Hasta cuántos días hacia adelante se puede reservar. De 1 a 365.',
  },
  horasRecordatorio: {
    label: 'Recordatorio (horas antes)',
    min: 25,
    max: 168,
    unidad: 'horas',
    hint: 'De 25 a 168. Sale al menos 25 h antes para que el paciente todavía pueda cancelar por su cuenta.',
  },
};
const CLAVES = Object.keys(REGLAS) as Clave[];

const TITULO = 'Reglas de reserva y recordatorio';
const BAJADA = 'Valen para la reserva online. Desde el panel podés cargar turnos sin estos límites.';

export function pestañaReglas(ctx: Contexto): HTMLElement {
  return cargable('las reglas', () => ctx.consultorio(), (c) => (ctx.puedeEditar ? formulario(ctx, c) : lectura(c)));
}

function formulario(ctx: Contexto, c: Consultorio): HTMLElement {
  const campos = Object.fromEntries(
    CLAVES.map((k) => {
      const r = REGLAS[k];
      const x = campo({ name: k, label: r.label, type: 'number', hint: r.hint, attrs: { inputmode: 'numeric', min: String(r.min), max: String(r.max), step: '1' } });
      x.input.value = String(c[k]);
      return [k, x];
    }),
  ) as Record<Clave, Campo>;

  const aviso = zonaAviso();
  const boton = botonEnviar('Guardar reglas');
  const form = tarjeta(
    'form',
    TITULO,
    BAJADA,
    el('div', { attrs: { class: 'form-grid form-grid--3' } }, ...CLAVES.map((k) => campos[k].wrap)),
    el('div', { attrs: { class: 'form-actions' } }, boton),
    aviso,
  ) as HTMLFormElement;

  alEnviar(form, boton, 'Guardando…', async () => {
    aviso.replaceChildren();
    const valores = {} as ReglasConsultorio;
    for (const k of CLAVES) {
      const r = REGLAS[k];
      const texto = campos[k].input.value.trim();
      const n = Number(texto);
      const ok = texto !== '' && Number.isInteger(n) && n >= r.min && n <= r.max;
      marcarError(campos[k], ok ? null : `Usá un valor de ${r.min} a ${r.max} ${r.unidad}.`);
      valores[k] = n;
    }
    if (enfocarPrimerError(Object.values(campos))) return;
    try {
      await ctx.guardar(valores);
      aviso.append(alerta('success', 'Reglas guardadas.', 'Se aplican a las próximas reservas online.'));
    } catch (e) {
      if (!(e instanceof ApiError && e.status === 400 && erroresDeApi(campos, e))) {
        aviso.append(alerta('danger', 'No pudimos guardar las reglas', mensajeDe(e)));
      }
    }
  });
  return form;
}

function lectura(c: Consultorio): HTMLElement {
  return tarjeta('div', TITULO, BAJADA, datosLectura(CLAVES.map((k) => [REGLAS[k].label, String(c[k])] as const)));
}
