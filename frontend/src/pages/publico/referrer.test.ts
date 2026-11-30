// Spec appointment-management-page: política de referrer (el token viaja en la URL de /t/{token}).
import { describe, expect, it } from 'vitest';
import indexHtml from '../../../index.html?raw';
import config from '../../../vite.config';

describe('Referrer-Policy: no-referrer', () => {
  it('index.html declara la meta de referrer', () => {
    expect(indexHtml).toContain('<meta name="referrer" content="no-referrer"');
  });

  it('el servidor de desarrollo y el de preview envían el header', () => {
    expect(config.server?.headers?.['Referrer-Policy']).toBe('no-referrer');
    expect(config.preview?.headers?.['Referrer-Policy']).toBe('no-referrer');
  });
});
