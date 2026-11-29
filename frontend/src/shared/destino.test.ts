import { describe, expect, it } from 'vitest';
import { destinoSeguro } from './destino';

describe('destinoSeguro', () => {
  it.each([
    ['/panel/pacientes', '/panel/pacientes'],
    ['/panel', '/panel'],
    ['//otro.example', '/panel'],
    ['https://otro.example/panel', '/panel'],
    ['/registro', '/panel'],
    ['/panelx', '/panel'],
    [null, '/panel'],
  ])('%s → %s', (volver, esperado) => {
    expect(destinoSeguro(volver)).toBe(esperado);
  });
});
