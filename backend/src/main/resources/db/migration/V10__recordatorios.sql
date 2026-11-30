-- C-15: recordatorios por turno (design D7, D10).
-- Verificado leyendo V4 y V7 (tarea 1.2): el CHECK de notificacion.estado no tiene nombre explícito, así que
-- PostgreSQL lo llamó notificacion_estado_check; turno solo tiene PK (id), sin UNIQUE (id, consultorio_id).

ALTER TABLE notificacion ADD COLUMN turno_id uuid;

-- Habilita la FK compuesta: un turno de otro consultorio se rechaza en la base. La PK ya garantiza la unicidad.
ALTER TABLE turno ADD CONSTRAINT turno_id_consultorio_key UNIQUE (id, consultorio_id);
ALTER TABLE notificacion ADD CONSTRAINT notificacion_turno_fk
    FOREIGN KEY (turno_id, consultorio_id) REFERENCES turno (id, consultorio_id);

ALTER TABLE notificacion DROP CONSTRAINT notificacion_estado_check;
ALTER TABLE notificacion ADD CONSTRAINT notificacion_estado_check
    CHECK (estado IN ('PENDIENTE', 'ENVIADA', 'FALLIDA', 'DESCARTADA'));

CREATE INDEX notificacion_turno_pendiente_idx ON notificacion (turno_id) WHERE estado = 'PENDIENTE';
