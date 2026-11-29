package ar.turnos.clinica;

/**
 * Pieza dental en notación FDI (design D3). Permanentes: cuadrantes 1-4, piezas 1-8. Temporarias: cuadrantes 5-8,
 * piezas 1-5. Es un estándar, no una decisión de producto: se valida de verdad y no como un rango.
 */
public record PiezaFdi(int codigo) {

    public PiezaFdi {
        if (!esValida(codigo)) {
            throw new PiezaFdiInvalidaException(codigo);
        }
    }

    public static boolean esValida(int codigo) {
        int cuadrante = codigo / 10;
        int numero = codigo % 10;
        return codigo > 0 && ((cuadrante >= 1 && cuadrante <= 4 && numero >= 1 && numero <= 8)
                || (cuadrante >= 5 && cuadrante <= 8 && numero >= 1 && numero <= 5));
    }

    public boolean esPermanente() {
        return codigo / 10 <= 4;
    }

    public boolean esTemporaria() {
        return !esPermanente();
    }
}
