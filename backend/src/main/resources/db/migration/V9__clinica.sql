-- C-19: ficha clínica append-only (design D1, D2 y D3). RN-CL-01: nunca UPDATE ni DELETE.
-- ATENCIÓN: V8 está reservada para C-17. Si una base de desarrollo ya aplicó V9 antes que V8, Flyway rechaza V8
-- (ver knowledge-base/entrega/C-19.md).

CREATE TABLE odontograma_registro (
    id             uuid PRIMARY KEY,
    consultorio_id uuid         NOT NULL REFERENCES consultorio (id),
    paciente_id    uuid         NOT NULL REFERENCES paciente (id),
    -- FDI real: permanentes 11-18, 21-28, 31-38, 41-48; temporarias 51-55, 61-65, 71-75, 81-85 (design D3).
    pieza          smallint     NOT NULL CHECK (
        (pieza / 10 BETWEEN 1 AND 4 AND pieza % 10 BETWEEN 1 AND 8)
        OR (pieza / 10 BETWEEN 5 AND 8 AND pieza % 10 BETWEEN 1 AND 5)),
    cara           varchar(20)  NOT NULL
        CHECK (cara IN ('OCLUSAL', 'MESIAL', 'DISTAL', 'VESTIBULAR', 'LINGUAL_PALATINA', 'PIEZA_COMPLETA')),
    -- Catálogo PROVISORIO (PA-05 abierta): ampliarlo requiere una migración nueva.
    estado         varchar(25)  NOT NULL
        CHECK (estado IN ('SANO', 'CARIES', 'OBTURADO', 'AUSENTE', 'EXTRACCION_INDICADA', 'CORONA', 'ENDODONCIA',
                          'IMPLANTE', 'SELLADOR')),
    situacion      varchar(15)  NOT NULL CHECK (situacion IN ('EXISTENTE', 'A_REALIZAR', 'REALIZADO')),
    nota           varchar(500),
    registrado_por uuid         NOT NULL REFERENCES usuario (id),
    registrado_at  timestamptz  NOT NULL DEFAULT now(),
    reemplaza_id   uuid REFERENCES odontograma_registro (id),
    CONSTRAINT odontograma_registro_reemplaza_key UNIQUE (reemplaza_id)
);
CREATE INDEX odontograma_registro_vigente_idx
    ON odontograma_registro (consultorio_id, paciente_id, pieza, cara, registrado_at DESC);

CREATE TABLE evolucion_clinica (
    id             uuid PRIMARY KEY,
    consultorio_id uuid        NOT NULL REFERENCES consultorio (id),
    paciente_id    uuid        NOT NULL REFERENCES paciente (id),
    turno_id       uuid REFERENCES turno (id),
    texto          text        NOT NULL CHECK (length(btrim(texto)) BETWEEN 1 AND 5000),
    autor_id       uuid        NOT NULL REFERENCES usuario (id),
    created_at     timestamptz NOT NULL DEFAULT now(),
    rectifica_id   uuid REFERENCES evolucion_clinica (id),
    CONSTRAINT evolucion_clinica_rectifica_key UNIQUE (rectifica_id)
);
CREATE INDEX evolucion_clinica_paciente_idx ON evolucion_clinica (consultorio_id, paciente_id, created_at DESC);

-- Mecanismo principal: corre también para el dueño de las tablas (mismo patrón que auditoria_append_only, V3).
CREATE FUNCTION clinica_inmutable() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION '% es append-only: no se permite % (RN-CL-01)', TG_TABLE_NAME, TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER odontograma_registro_append_only
    BEFORE UPDATE OR DELETE ON odontograma_registro
    FOR EACH ROW EXECUTE FUNCTION clinica_inmutable();

CREATE TRIGGER evolucion_clinica_append_only
    BEFORE UPDATE OR DELETE ON evolucion_clinica
    FOR EACH ROW EXECUTE FUNCTION clinica_inmutable();

-- Defensa adicional (no es la garantía): un rol de aplicación distinto del dueño no podría modificar la ficha.
REVOKE UPDATE, DELETE ON odontograma_registro, evolucion_clinica FROM PUBLIC;
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'turnos_app') THEN
        EXECUTE 'REVOKE UPDATE, DELETE ON odontograma_registro, evolucion_clinica FROM turnos_app';
    END IF;
END $$;
