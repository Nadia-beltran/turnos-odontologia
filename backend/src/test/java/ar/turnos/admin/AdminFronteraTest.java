package ar.turnos.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Frontera de {@code admin/} (C-23 D1, RN-SG-03): escanea el código fuente y falla si el módulo usa el modo sistema, lee
 * datos de pacientes o ficha clínica, o consulta SQL fuera de {@code MetricasPlataforma}. Es un chequeo por texto: no
 * reemplaza la revisión del PR ni los tests de integración con datos de pacientes.
 */
class AdminFronteraTest {

    private static final Path FUENTES = Path.of("src/main/java/ar/turnos/admin");

    private static final Pattern PROHIBIDOS = Pattern.compile(String.join("|",
            "comoSistema\\s*\\(",
            "import\\s+ar\\.turnos\\.(pacientes|clinica|listaespera)\\.",
            "import\\s+ar\\.turnos\\.turnos\\.(?!TurnoEstado;)",
            "\\b(paciente|odontograma_registro|evolucion_clinica|inscripcion_espera|oferta_\\w+|token_\\w+|usuario|sillon)\\b",
            "\\b(destinatario|payload)\\b"));

    private static final Pattern SQL = Pattern.compile("createNativeQuery|JdbcTemplate");

    /** Quita comentarios y Javadoc: la frontera es sobre el código, no sobre lo que se explica en prosa. */
    static String sinComentarios(String fuente) {
        return fuente.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", "");
    }

    static List<String> infracciones(Path carpeta) throws IOException {
        List<String> r = new ArrayList<>();
        try (Stream<Path> archivos = Files.walk(carpeta)) {
            for (Path p : archivos.filter(f -> f.toString().endsWith(".java")).toList()) {
                String codigo = sinComentarios(Files.readString(p));
                var prohibido = PROHIBIDOS.matcher(codigo);
                while (prohibido.find()) {
                    r.add(p.getFileName() + ": " + prohibido.group());
                }
                if (!p.getFileName().toString().equals("MetricasPlataforma.java") && SQL.matcher(codigo).find()) {
                    r.add(p.getFileName() + ": SQL fuera de MetricasPlataforma");
                }
            }
        }
        return r;
    }

    @Test
    void adminNoUsaModoSistemaNiLeePacientesNiHaceSqlFueraDeMetricas() throws IOException {
        assertThat(FUENTES).isDirectory();

        assertThat(infracciones(FUENTES)).isEmpty();
    }

    @Test
    void detectaElModoSistemaYIgnoraLosComentarios(@TempDir Path tmp) throws IOException {
        Files.writeString(tmp.resolve("Mala.java"),
                "class Mala { void f() { TenantContext.comoSistema(() -> 1); /* paciente en comentario */ } }");

        assertThat(infracciones(tmp)).hasSize(1).first().asString().contains("comoSistema");
    }

    @Test
    void detectaLecturaDePacientesYSqlFueraDeMetricas(@TempDir Path tmp) throws IOException {
        Files.writeString(tmp.resolve("Otra.java"),
                "import ar.turnos.pacientes.Paciente;\nclass Otra { String s = \"select 1 from paciente\"; JdbcTemplate j; }");

        assertThat(infracciones(tmp)).hasSizeGreaterThanOrEqualTo(3);
    }
}
