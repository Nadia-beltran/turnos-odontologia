# Spec Delta

## MODIFIED Requirements

### Requirement: Header CSRF en los métodos que modifican
En toda request con método `POST`, `PUT`, `PATCH` o `DELETE`, el cliente SHALL enviar el header `X-XSRF-TOKEN` con el valor de la cookie `XSRF-TOKEN`. Si esa cookie no existe, el cliente SHALL obtenerla primero con un `GET` a la API que la emite y luego enviar la request con el header. En `GET` y `HEAD` MUST NOT enviar ese header.

#### Scenario: POST con cookie XSRF-TOKEN presente
- **WHEN** existe la cookie `XSRF-TOKEN` con valor `abc` y una pantalla envía un `POST`
- **THEN** la request lleva el header `X-XSRF-TOKEN: abc`

#### Scenario: GET sin header CSRF
- **WHEN** una pantalla envía un `GET`
- **THEN** la request no lleva el header `X-XSRF-TOKEN`

#### Scenario: POST sin cookie
- **WHEN** no existe la cookie `XSRF-TOKEN` y una pantalla envía un `POST`
- **THEN** el cliente hace antes un `GET` que obtiene la cookie, sin informar su respuesta como error, y el `POST` sale con el header `X-XSRF-TOKEN`

#### Scenario: El servidor no entrega la cookie
- **WHEN** no existe la cookie `XSRF-TOKEN` y el `GET` previo tampoco la deja
- **THEN** el `POST` sale sin el header y el rechazo del servidor se informa como cualquier otro error
