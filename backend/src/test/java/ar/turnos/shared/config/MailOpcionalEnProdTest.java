package ar.turnos.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * En prod {@code spring.mail.host} vale {@code ${SPRING_MAIL_HOST:}} (DD-16, PA-03). Aunque quede vacío tiene que
 * existir un {@link JavaMailSender}: sin él, {@code EnviadorSmtp} (C-05) no se crea y el backend no arranca.
 */
class MailOpcionalEnProdTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class));

    @Test
    void hostVacioIgualCreaElJavaMailSender() {
        contexto.withPropertyValues("spring.mail.host=", "spring.mail.port=587")
                .run(ctx -> assertThat(ctx).hasSingleBean(JavaMailSender.class));
    }
}
