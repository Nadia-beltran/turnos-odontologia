-- C-06: bloqueo por intentos y tokens de cuenta (design D3 y D4).
-- Versión 5.1 para quedar antes de V6 (C-08) y no romper el orden de Flyway.
ALTER TABLE usuario
    ADD COLUMN intentos_fallidos smallint NOT NULL DEFAULT 0,
    ADD COLUMN bloqueado_hasta   timestamptz;

-- Solo se guarda el hash SHA-256 del token (RN-SG-01). consultorio_id es nullable por simetría con usuario.
CREATE TABLE token_cuenta (
    id             uuid PRIMARY KEY,
    usuario_id     uuid         NOT NULL REFERENCES usuario (id),
    consultorio_id uuid         REFERENCES consultorio (id),
    tipo           varchar(30)  NOT NULL CHECK (tipo IN ('VERIFICACION_EMAIL', 'RECUPERACION_CONTRASENA')),
    token_hash     char(64)     NOT NULL UNIQUE,
    expira_at      timestamptz  NOT NULL,
    usado_at       timestamptz,
    created_at     timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX token_cuenta_usuario_tipo_idx ON token_cuenta (usuario_id, tipo);
