# Tasks

## 0. Antes de implementar

- [ ] 0.1 Revisar con el equipo las Preguntas abiertas P1 a P14 del design; sin respuesta se aplican los valores por defecto

## 1. Esquema y entidades (D1, D2)

- [x] 1.1 `V8__lista_espera.sql`: `inscripcion_espera`, `oferta_hueco`, `oferta_envio` con los CHECK, UNIQUE e índices de D2, y `notificacion.oferta_envio_id`. Test de esquema (Testcontainers): índice único parcial `ACTIVA`, UNIQUE de `turno_liberado_id` y de `token_hash`, CHECK de rango, de `fin > inicio` y de `TOMADA` ⇔ `turno_asignado_id`
- [x] 1.2 Entidades `InscripcionEspera`, `OfertaHueco` (`@Version`) y `OfertaEnvio` sobre `BaseTenantEntity`, enums de estado con transiciones como métodos, repositorios; `Notificacion` permite vincular `ofertaEnvioId`. Test unitario de transiciones válidas e inválidas
- [x] 1.3 `ListaEsperaAislamientoIntegrationTest extends AbstractTenantIsolationTest`: listado propio, búsqueda por id ajeno, alta, modificación ajena y consulta sin contexto para las tres entidades

## 2. Inscripción y baja (D3, D4, D10, D11, D12)

- [x] 2.1 `ReglasListaEspera` (rango, hoy y horizonte en la zona del consultorio) con test unitario de bordes (hoy, último día del horizonte, rango invertido, cambio de día por zona)
- [x] 2.2 `ReservaPublicaService.resolverPaciente` público, sin cambio de comportamiento; los tests de C-14 siguen en verde
- [x] 2.3 Plantillas `inscripcion_espera` y `oferta_hueco` (`.html` y `.txt`); sumarlas al test parametrizado de `PlantillasEmailTest`, sin DNI en la salida
- [x] 2.4 `POST /api/public/c/{slug}/lista-espera`, `POST /api/public/lista-espera/baja/{token}`, `ListaEsperaExceptionHandler`
- [x] 2.5 Límite de tasa por IP en `POST /api/public/c/*/lista-espera` con el `LimiteTasaFilter` de C-06 y `app.public.limite-tasa.inscripciones` en `application.yml` (D11). Test de integración: tercer pedido con cupo 2 → 429 sin crear nada, otra IP no se afecta, el cupo no consume el de reservas ni consultas
- [x] 2.6 Tests de integración: inscripción válida (201, email, auditoría), activa duplicada 409, dos inscripciones simultáneas (una 201 y una 409), rango fuera de horizonte 400, prestación no reservable 404, apellido igual (reusa y actualiza contacto), apellido distinto 422, reinscripción tras baja, baja con token de inscripción y de oferta, baja repetida, baja de asignada, token desconocido 404

## 3. Ofertas al liberarse un turno (D5)

- [x] 3.1 Consulta JPQL de inscripciones compatibles (rango por día local, prestación que entra, paciente distinto, prestación activa y reservable, orden por antigüedad, máximo 20)
- [x] 3.2 `OfertaListener` (`AFTER_COMMIT` + `REQUIRES_NEW` + `ejecutarCon`): anticipación, sobreturno, idempotencia, oferta, envíos, `OFERTA_HUECO` con `oferta_envio_id`, `EXPIRADA` sin compatibles, auditoría `OFERTA_CREADA`
- [x] 3.3 Tests de integración: cancelación y reprogramación crean oferta; liberación cercana y sobreturno no; transacción revertida no; aviso repetido una sola oferta; compatibilidad (rango, prestación más larga, paciente liberador, otro consultorio); tope de 20 por antigüedad; sin compatibles `EXPIRADA` y horario visible en la disponibilidad online; fallo del listener no revierte la cancelación

## 4. Consulta y aceptación (D6, D7)

- [x] 4.1 `GET /api/public/ofertas/{token}` y `POST /api/public/ofertas/{token}/aceptar` vía `TurnoService.crear` + `confirmar`; manejo de `HorarioOcupadoException` con transacción nueva que anula solo si sigue `ABIERTA`; conflicto de versión → 409
- [x] 4.2 Tests de integración: GET abierta, tomada y token desconocido; aceptación feliz (turno `LISTA_ESPERA` `CONFIRMADO`, oferta `TOMADA`, inscripción `ASIGNADA`, la otra sigue `ACTIVA`, `RESERVA_CONFIRMADA`, auditoría); ya tomada 409 (también el mismo destinatario repitiendo); expirada 410 (estado `EXPIRADA` y `ABIERTA` vencida sin tick); inscripción cancelada 410; horario ocupado por reserva online → 409 y `ANULADA`; prestación de la inscripción; token desconocido 404
- [x] 4.3 Test de concurrencia: dos hilos aceptan la misma oferta (repetido varias veces, como C-10); exactamente un 200 y un 409, un solo turno activo, oferta `TOMADA`, nunca `ANULADA`

## 5. Tick y panel (D8, D9)

- [x] 5.1 `ExpirarOfertasTarea` y `VencerInscripcionesTarea` (`TareaPeriodica`); tests: oferta vencida, vigente y tomada; inscripción vencida según la zona del consultorio (borde de medianoche); tick repetido sin cambios; varios consultorios
- [x] 5.2 `GET /api/lista-espera` y `DELETE /api/lista-espera/{id}`; tests: listado solo del consultorio y sin DNI, ofertas desde hoy con estado y envíos, baja activa 204 y auditada, cancelada 204, asignada 409, ajena 404, 401 y 403

## 6. Cierre

- [x] 6.1 Test de logs: inscripción, oferta y aceptación de un paciente ficticio sin nombre, apellido, DNI, email, teléfono ni tokens en claro en los logs capturados
- [ ] 6.2 `./gradlew test` en `backend/` en verde en local (integración omitida sin Docker); `./gradlew build` en verde en el CI del PR
- [x] 6.3 Actualizar KB 04 (`oferta_envio.consultorio_id`, timestamps, `notificacion.oferta_envio_id`) y escribir el handoff `knowledge-base/entrega/C-17.md`: endpoints y contratos de error para C-18, datos para C-21, preguntas abiertas resueltas o pendientes, y que la integración no corrió en local
