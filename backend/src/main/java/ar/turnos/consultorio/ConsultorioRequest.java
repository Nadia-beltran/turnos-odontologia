package ar.turnos.consultorio;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Reemplazo de datos y reglas del consultorio. Los topes de las reglas son los del CHECK de V6. */
public record ConsultorioRequest(
        @NotBlank @Size(max = 120) String nombre,
        @NotBlank @Size(min = 3, max = 60) @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$",
                message = "solo minúsculas, números y guiones, sin guion al principio ni al final") String slug,
        @NotBlank @Email @Size(max = 254) String emailContacto,
        @Size(max = 30) String telefono,
        @Size(max = 200) String direccion,
        @NotNull @Min(0) @Max(10080) Integer anticipacionMinimaReservaMin,
        @NotNull @Min(1) @Max(365) Integer horizonteReservaDias,
        @NotNull @Min(25) @Max(168) Integer horasRecordatorio) {
}
