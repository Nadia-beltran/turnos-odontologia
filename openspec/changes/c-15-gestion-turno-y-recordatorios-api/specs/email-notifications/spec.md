# Spec Delta

## ADDED Requirements

### Requirement: Notificaciones descartadas
Una notificación `PENDIENTE` SHALL poder pasar a `DESCARTADA` cuando el evento que la originó deja de tener sentido (p. ej., el turno de un recordatorio ya no está activo). Una notificación `DESCARTADA` MUST NOT enviarse ni reintentarse, MUST NOT contar para la cuota diaria y MUST NOT mostrarse como fallida. Solo una `PENDIENTE` puede descartarse.

#### Scenario: Descartada no se envía
- **GIVEN** (DADO) una notificación vencida del consultorio A que pasó a `DESCARTADA`
- **WHEN** (CUANDO) corre el procesamiento
- **THEN** (ENTONCES) el servidor SMTP no recibe ese email y la notificación sigue `DESCARTADA`, sin intentos ni fecha de envío

#### Scenario: Descartada fuera de la cuota
- **GIVEN** (DADO) una cuota diaria de 2 envíos y una notificación descartada hoy
- **WHEN** (CUANDO) corre el procesamiento con 2 notificaciones vencidas y `PENDIENTE`
- **THEN** (ENTONCES) se envían las 2

#### Scenario: Enviada no se descarta
- **GIVEN** (DADO) una notificación `ENVIADA`
- **WHEN** (CUANDO) se intenta descartarla
- **THEN** (ENTONCES) sigue `ENVIADA` con su fecha de envío

### Requirement: Notificación vinculada a un turno
Una notificación SHALL poder vincularse a un turno del mismo consultorio, para descartarla o volver a verificarla según el estado del turno. El vínculo es opcional: las notificaciones sin turno (verificación de email, recuperación de contraseña, ofertas) se comportan como hasta ahora.

#### Scenario: Notificación sin turno
- **WHEN** (CUANDO) se encola una `VERIFICACION_EMAIL` sin turno
- **THEN** (ENTONCES) se acepta y se envía como cualquier notificación vencida

#### Scenario: Turno de otro consultorio
- **GIVEN** (DADO) un turno del consultorio B
- **WHEN** (CUANDO) en el contexto del consultorio A se intenta encolar una notificación vinculada a ese turno
- **THEN** (ENTONCES) la operación falla y no queda ninguna notificación encolada
