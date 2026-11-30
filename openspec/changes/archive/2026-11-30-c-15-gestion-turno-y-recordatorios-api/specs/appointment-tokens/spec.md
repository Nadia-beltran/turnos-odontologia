# Spec Delta

## MODIFIED Requirements

### Requirement: Resolución del token
Con un token vigente, el sistema SHALL devolver el turno y su consultorio, sin que el cliente indique el consultorio (RN-MT-02). Un token inexistente, revocado o vencido MUST rechazarse distinguiendo esos tres casos. Desde el inicio del turno el token está vencido. El rechazo de un token revocado o vencido SHALL identificar el consultorio del turno, para poder mostrar su contacto; el de un token inexistente MUST NOT identificar ningún consultorio.

#### Scenario: Token vigente
- **GIVEN** (DADO) un token emitido para un turno del consultorio A que empieza mañana
- **WHEN** (CUANDO) se resuelve ese token sin consultorio en el contexto
- **THEN** (ENTONCES) se obtiene ese turno y el consultorio A

#### Scenario: Token revocado
- **GIVEN** (DADO) un token revocado de un turno del consultorio A
- **WHEN** (CUANDO) se resuelve
- **THEN** (ENTONCES) la operación falla como token revocado e identifica el consultorio A

#### Scenario: Token en el instante de inicio
- **GIVEN** (DADO) un token del consultorio A cuyo turno empieza exactamente en el instante actual
- **WHEN** (CUANDO) se resuelve
- **THEN** (ENTONCES) la operación falla como token vencido e identifica el consultorio A

#### Scenario: Token desconocido
- **WHEN** (CUANDO) se resuelve un texto que nunca se emitió como token
- **THEN** (ENTONCES) la operación falla como token inexistente, sin identificar ningún consultorio
