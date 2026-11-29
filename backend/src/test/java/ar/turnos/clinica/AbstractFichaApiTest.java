package ar.turnos.clinica;

import java.util.UUID;

import ar.turnos.consultorio.AbstractConfiguracionApiTest;

/** Base de los tests HTTP de la ficha: consultorios reales por la API de registro y pacientes ficticios por JDBC. */
abstract class AbstractFichaApiTest extends AbstractConfiguracionApiTest {

    static final String TEXTO = "TEXTO-CLINICO-FICTICIO";
    static final String NOTA = "NOTA-FICTICIA";

    protected UUID paciente(Clinica c, String dni) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, ?, 'Paciente', 'Ficticio', ?, '+54 11 0000-0001')",
                id, c.id(), dni, "paciente." + dni + "@example.com");
        return id;
    }

    protected static String registroJson(int pieza, String cara, String estado, String nota, UUID reemplaza) {
        return "{\"pieza\":" + pieza + ",\"cara\":\"" + cara + "\",\"estado\":\"" + estado
                + "\",\"situacion\":\"EXISTENTE\"" + (nota == null ? "" : ",\"nota\":\"" + nota + "\"")
                + (reemplaza == null ? "" : ",\"reemplazaId\":\"" + reemplaza + "\"") + "}";
    }

    protected static String evolucionJson(String texto, UUID turno, UUID rectifica) {
        return "{\"texto\":\"" + texto + "\"" + (turno == null ? "" : ",\"turnoId\":\"" + turno + "\"")
                + (rectifica == null ? "" : ",\"rectificaId\":\"" + rectifica + "\"") + "}";
    }
}
