package ar.turnos.turnos;

public class TokenVigenteExistenteException extends RuntimeException {

    public TokenVigenteExistenteException() {
        super("El turno ya tiene un token de gestión vigente.");
    }
}
