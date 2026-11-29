# Spec Delta

## MODIFIED Requirements

### Requirement: Cuenta sin consultorio
Si el usuario actual es `ADMIN_SAAS`, el panel del consultorio SHALL llevarlo a `/admin`, reemplazando la entrada del historial, en lugar de mostrar el shell del consultorio.

#### Scenario: Administrador SaaS
- **WHEN** un `ADMIN_SAAS` inicia sesión y llega a `/panel`
- **THEN** termina en `/admin` y no se muestra la navegación del consultorio

#### Scenario: Administrador SaaS en una sección del consultorio
- **GIVEN** (DADO) una sesión del `ADMIN_SAAS`
- **WHEN** (CUANDO) abre `/panel/agenda`
- **THEN** (ENTONCES) termina en `/admin` sin que se pida ninguna API del consultorio
