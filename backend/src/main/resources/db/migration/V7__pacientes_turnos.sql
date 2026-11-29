-- C-10: pacientes, turnos y tokens de gestión (design D1). btree_gist ya está desde V1.
CREATE TABLE paciente (
    id               uuid PRIMARY KEY,
    consultorio_id   uuid         NOT NULL REFERENCES consultorio (id),
    dni              varchar(12)  NOT NULL CHECK (dni ~ '^[0-9]{7,9}$'),
    nombre           varchar(80)  NOT NULL,
    apellido         varchar(80)  NOT NULL,
    email            varchar(254) NOT NULL,
    telefono         varchar(30)  NOT NULL,
    fecha_nacimiento date,
    version          integer      NOT NULL DEFAULT 0,
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT paciente_consultorio_dni_key UNIQUE (consultorio_id, dni)
);
CREATE INDEX paciente_busqueda_idx ON paciente (consultorio_id, apellido, nombre);

CREATE TABLE turno (
    id                      uuid PRIMARY KEY,
    consultorio_id          uuid        NOT NULL REFERENCES consultorio (id),
    sillon_id               uuid        NOT NULL REFERENCES sillon (id),
    paciente_id             uuid        NOT NULL REFERENCES paciente (id),
    prestacion_id           uuid        NOT NULL REFERENCES prestacion (id),
    inicio                  timestamptz NOT NULL,
    fin                     timestamptz NOT NULL,
    estado                  varchar(20) NOT NULL
        CHECK (estado IN ('RESERVADO', 'CONFIRMADO', 'CANCELADO', 'REPROGRAMADO', 'ATENDIDO', 'AUSENTE')),
    origen                  varchar(20) NOT NULL CHECK (origen IN ('ONLINE', 'CONSULTORIO', 'LISTA_ESPERA')),
    es_sobreturno           boolean     NOT NULL DEFAULT false,
    turno_origen_id         uuid REFERENCES turno (id),
    cancelado_por           varchar(20) CHECK (cancelado_por IN ('PACIENTE', 'CONSULTORIO', 'SISTEMA')),
    cancelado_at            timestamptz,
    recordatorio_enviado_at timestamptz,
    version                 integer     NOT NULL DEFAULT 0,
    created_at              timestamptz NOT NULL DEFAULT now(),
    updated_at              timestamptz NOT NULL DEFAULT now(),
    -- Sin esto un rango vacío (fin = inicio) nunca se superpone y escaparía a la exclusión.
    CHECK (fin > inicio),
    CHECK ((cancelado_por IS NULL) = (cancelado_at IS NULL)),
    CONSTRAINT turno_sin_solapamiento EXCLUDE USING gist (
        sillon_id WITH =,
        tstzrange(inicio, fin, '[)') WITH &&
    ) WHERE (estado IN ('RESERVADO', 'CONFIRMADO', 'ATENDIDO', 'AUSENTE') AND NOT es_sobreturno)
);
CREATE INDEX turno_consultorio_inicio_idx ON turno (consultorio_id, inicio);
CREATE INDEX turno_paciente_inicio_idx ON turno (paciente_id, inicio);

CREATE TABLE token_gestion (
    id             uuid PRIMARY KEY,
    consultorio_id uuid        NOT NULL REFERENCES consultorio (id),
    turno_id       uuid        NOT NULL REFERENCES turno (id),
    token_hash     char(64)    NOT NULL UNIQUE,
    expira_at      timestamptz NOT NULL,
    revocado_at    timestamptz,
    created_at     timestamptz NOT NULL DEFAULT now()
);
-- Un token vigente por turno (KB 04).
CREATE UNIQUE INDEX token_gestion_vigente_idx ON token_gestion (turno_id) WHERE revocado_at IS NULL;
