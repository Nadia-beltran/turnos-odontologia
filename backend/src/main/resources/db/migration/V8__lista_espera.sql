-- C-17: lista de espera (design D2). No se edita ninguna migración anterior.
CREATE TABLE inscripcion_espera (
    id              uuid PRIMARY KEY,
    consultorio_id  uuid        NOT NULL REFERENCES consultorio (id),
    paciente_id     uuid        NOT NULL REFERENCES paciente (id),
    prestacion_id   uuid REFERENCES prestacion (id),
    fecha_desde     date        NOT NULL,
    fecha_hasta     date        NOT NULL,
    estado          varchar(20) NOT NULL CHECK (estado IN ('ACTIVA', 'ASIGNADA', 'CANCELADA', 'VENCIDA')),
    token_baja_hash char(64)    NOT NULL UNIQUE,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT inscripcion_espera_rango CHECK (fecha_hasta >= fecha_desde)
);
-- Una inscripción activa por paciente y consultorio (RN-LE-01).
CREATE UNIQUE INDEX inscripcion_espera_activa_idx ON inscripcion_espera (consultorio_id, paciente_id) WHERE estado = 'ACTIVA';
CREATE INDEX inscripcion_espera_busqueda_idx ON inscripcion_espera (consultorio_id, estado, created_at);

CREATE TABLE oferta_hueco (
    id                uuid PRIMARY KEY,
    consultorio_id    uuid        NOT NULL REFERENCES consultorio (id),
    sillon_id         uuid        NOT NULL REFERENCES sillon (id),
    turno_liberado_id uuid        NOT NULL UNIQUE REFERENCES turno (id),
    prestacion_id     uuid        NOT NULL REFERENCES prestacion (id),
    inicio            timestamptz NOT NULL,
    fin               timestamptz NOT NULL,
    estado            varchar(20) NOT NULL CHECK (estado IN ('ABIERTA', 'TOMADA', 'EXPIRADA', 'ANULADA')),
    turno_asignado_id uuid REFERENCES turno (id),
    expira_at         timestamptz NOT NULL,
    version           integer     NOT NULL DEFAULT 0,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT oferta_hueco_rango CHECK (fin > inicio),
    CONSTRAINT oferta_hueco_tomada CHECK ((estado = 'TOMADA') = (turno_asignado_id IS NOT NULL))
);
CREATE INDEX oferta_hueco_vencimiento_idx ON oferta_hueco (estado, expira_at);
CREATE INDEX oferta_hueco_panel_idx ON oferta_hueco (consultorio_id, inicio);

CREATE TABLE oferta_envio (
    id             uuid PRIMARY KEY,
    consultorio_id uuid        NOT NULL REFERENCES consultorio (id),
    oferta_id      uuid        NOT NULL REFERENCES oferta_hueco (id),
    inscripcion_id uuid        NOT NULL REFERENCES inscripcion_espera (id),
    token_hash     char(64)    NOT NULL UNIQUE,
    enviado_at     timestamptz NOT NULL,
    aceptado_at    timestamptz,
    created_at     timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT oferta_envio_destinatario_key UNIQUE (oferta_id, inscripcion_id)
);
CREATE INDEX oferta_envio_inscripcion_idx ON oferta_envio (inscripcion_id);

-- Vínculo del email de oferta con su envío (handoff de C-05, KB 11).
ALTER TABLE notificacion ADD COLUMN oferta_envio_id uuid REFERENCES oferta_envio (id);
