package ar.turnos.admin;

/** Estados que el ADMIN_SAAS puede pedir; así Jackson rechaza con 400 cualquier otro (C-23 D2). */
public enum EstadoAdministrable {
    ACTIVO, SUSPENDIDO
}
