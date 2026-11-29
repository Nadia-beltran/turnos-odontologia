package ar.turnos.consultorio;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.ElementType.RECORD_COMPONENT;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/** El número debe ser múltiplo de 5 (duración de las prestaciones). Un valor nulo lo decide {@code @NotNull}. */
@Documented
@Constraint(validatedBy = MultiploDeCinco.Validador.class)
@Target({ FIELD, PARAMETER, RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
public @interface MultiploDeCinco {

    String message() default "debe ser múltiplo de 5";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<MultiploDeCinco, Integer> {

        @Override
        public boolean isValid(Integer valor, ConstraintValidatorContext contexto) {
            return valor == null || valor % 5 == 0;
        }
    }
}
