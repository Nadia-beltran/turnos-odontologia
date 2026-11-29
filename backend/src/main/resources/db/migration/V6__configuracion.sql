-- C-08: configuración del consultorio (design D1). Reglas de reserva, prestaciones, horario semanal y bloqueos.
-- Los topes superiores de las reglas (7 días, 365 días, 168 h) son una suposición razonable, no vienen de la KB.
ALTER TABLE consultorio
    ADD COLUMN anticipacion_minima_reserva_min integer NOT NULL DEFAULT 60
        CONSTRAINT consultorio_anticipacion_check CHECK (anticipacion_minima_reserva_min BETWEEN 0 AND 10080),
    ADD COLUMN horizonte_reserva_dias integer NOT NULL DEFAULT 60
        CONSTRAINT consultorio_horizonte_check CHECK (horizonte_reserva_dias BETWEEN 1 AND 365),
    ADD COLUMN horas_recordatorio integer NOT NULL DEFAULT 48
        CONSTRAINT consultorio_recordatorio_check CHECK (horas_recordatorio BETWEEN 25 AND 168);

CREATE TABLE prestacion (
    id                uuid PRIMARY KEY,
    consultorio_id    uuid         NOT NULL REFERENCES consultorio (id),
    nombre            varchar(80)  NOT NULL,
    duracion_min      integer      NOT NULL CHECK (duracion_min BETWEEN 5 AND 480 AND duracion_min % 5 = 0),
    reservable_online boolean      NOT NULL DEFAULT true,
    activa            boolean      NOT NULL DEFAULT true,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    updated_at        timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT prestacion_consultorio_nombre_key UNIQUE (consultorio_id, nombre)
);

-- Varias franjas por día; que no se superpongan lo valida el servicio (04), con reemplazo atómico (D3).
CREATE TABLE horario_atencion (
    id             uuid PRIMARY KEY,
    consultorio_id uuid        NOT NULL REFERENCES consultorio (id),
    dia_semana     smallint    NOT NULL CHECK (dia_semana BETWEEN 1 AND 7),
    hora_inicio    time        NOT NULL,
    hora_fin       time        NOT NULL,
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    CHECK (hora_fin > hora_inicio)
);
CREATE INDEX horario_atencion_consultorio_idx ON horario_atencion (consultorio_id, dia_semana, hora_inicio);

CREATE TABLE bloqueo (
    id             uuid PRIMARY KEY,
    consultorio_id uuid         NOT NULL REFERENCES consultorio (id),
    inicio         timestamptz  NOT NULL,
    fin            timestamptz  NOT NULL,
    tipo           varchar(20)  NOT NULL CHECK (tipo IN ('FERIADO', 'VACACIONES', 'OTRO')),
    motivo         varchar(120),
    creado_por     uuid REFERENCES usuario (id),
    created_at     timestamptz  NOT NULL DEFAULT now(),
    updated_at     timestamptz  NOT NULL DEFAULT now(),
    CHECK (fin > inicio)
);
CREATE INDEX bloqueo_consultorio_inicio_idx ON bloqueo (consultorio_id, inicio);

-- Backfill: los consultorios que ya existen reciben las prestaciones sugeridas y el horario por defecto.
-- Repite a propósito la lista de ConfiguracionInicialListener (una migración no puede depender del código).
INSERT INTO prestacion (id, consultorio_id, nombre, duracion_min)
SELECT gen_random_uuid(), c.id, p.nombre, p.duracion_min
FROM consultorio c
CROSS JOIN (VALUES ('Consulta', 30), ('Limpieza', 45), ('Arreglo/obturación', 45), ('Extracción', 60), ('Control', 20))
    AS p (nombre, duracion_min);

INSERT INTO horario_atencion (id, consultorio_id, dia_semana, hora_inicio, hora_fin)
SELECT gen_random_uuid(), c.id, d.dia, TIME '09:00', TIME '18:00'
FROM consultorio c
CROSS JOIN generate_series(1, 5) AS d (dia);
