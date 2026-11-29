# Handoff C-06-limite-tasa-me: el límite de tasa de auth deja afuera `GET /api/auth/me`

- Origen: decisión abierta de C-07 (handoff `C-07.md`). Zona de C-06 (auth, CRÍTICO). Cambio aprobado por m1 el 2026-11-29.
- Modo: ODD, confirmado por m1. Sin change OpenSpec.
- Estado: implementado y verificado en local. Rama `C-06-limite-tasa-me`, sin PR al escribir esto.

## Qué se hizo

- `backend/src/main/java/ar/turnos/auth/AuthConfig.java`: el `LimiteTasaFilter` de auth pasa de `/api/auth/**` a `POST /api/auth/**`.
  - La única ruta GET bajo `/api/auth` es `me`. No recibe credenciales ni tokens, y el guard del panel (C-07) la llama en cada navegación. Con el límite provisional de 30 por minuto por IP, navegar rápido daba 429.
  - Login, logout, registro, verificar, reenviar, recuperar y restablecer siguen limitados igual.
- `LimiteTasaIntegrationTest`: nuevo caso `consultarLaSesionNoConsumeElCupo`. Con límite 3, cinco `me` dan 401 y el login siguiente no da 429.
- `knowledge-base/08_arquitectura_propuesta.md` §Seguridad: dice "los POST de `/api/auth/**`" y por qué `me` queda fuera.
- El spec `user-session` no cambia: habla de "rutas de autenticación" y sus escenarios son de login.

## Cómo se verificó

- `./gradlew test` en `backend/`: BUILD SUCCESSFUL. Los tests de Testcontainers, incluido el nuevo, se omiten en local (sin Docker); los corre el CI del PR.
- En vivo con `bootRun` (perfil `dev`): 40 `GET /api/auth/me` seguidos desde la misma IP dieron 40 × 401, sin 429. 32 `POST /api/auth/login` dieron 30 × 403 (sin CSRF desde `curl`) y 2 × 429: el límite corta en el pedido 31.

## Decisiones

- Se descartó cachear el usuario en el frontend, porque contradice D3 de C-07 (guard sin caché).
- Se descartó excluir solo `me` con un matcher negado: limitar por método es más simple y sigue el patrón de `SecurityConfig` con las reservas públicas.
- Sigue abierto: el tope de 30 por minuto es provisional (pregunta abierta 4 de C-06), y detrás de un proxy todos comparten IP hasta que C-03 configure las cabeceras reenviadas.

## Contexto Git

- Rama `C-06-limite-tasa-me` desde `origin/main` en `1b0cacf`.

## Uso (active-delivery)

- Tiempo: desde 2026-11-29T18:08:30Z (creación de la rama). Misma sesión que C-07.
- Modelo: Claude Opus 5.5 (Claude Code, desktop). Contribuyente: m1.
- Tokens y costo: pendientes. Hay que leerlos del contador del cliente.

## Campos de equipo

- **Result**: navegar el panel ya no consume el cupo de auth.
- **PR and SHA**: pendiente.
- **Verification**: ver "Cómo se verificó".
- **Remaining work**: PR y CI. Fijar el tope definitivo con el equipo.
- **Next owner**: m1.
- **Blockers**: ninguno.
