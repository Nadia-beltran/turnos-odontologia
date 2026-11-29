package ar.turnos.pacientes;

/** Normalización del DNI (RN-PA-02, design D9). */
public final class Dni {

    private Dni() {
    }

    /**
     * Quita puntos, espacios y guiones. No descarta letras: convertir un documento extranjero en un DNI por accidente
     * sería peor que rechazarlo (PA-06).
     *
     * @throws DniInvalidoException si queda algo que no es dígito o el largo no está entre 7 y 9
     */
    public static String normalizar(String ingresado) {
        if (ingresado == null) {
            throw new DniInvalidoException();
        }
        String dni = ingresado.replaceAll("[.\\s-]", "");
        if (!dni.matches("[0-9]{7,9}")) {
            throw new DniInvalidoException();
        }
        return dni;
    }
}
