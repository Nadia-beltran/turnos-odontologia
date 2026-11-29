package ar.turnos.listaespera;

/** Token o id inexistente (o de otro consultorio): 404 sin revelar nada más. */
class NoEncontradoListaEsperaException extends RuntimeException {

    NoEncontradoListaEsperaException() {
        super("No encontramos lo que buscás.");
    }
}
