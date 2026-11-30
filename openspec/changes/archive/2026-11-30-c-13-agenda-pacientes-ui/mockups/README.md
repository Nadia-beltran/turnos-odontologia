# Mockups C-13: agenda y pacientes

- **Design system**: revisión 1. Agenda tomada de `design-system/components.html` §Panel del consultorio (grilla, eventos, `segmented`) y tabla de pacientes de §Avisos, tablas y estados vacíos.
- **Approval**: pendiente.
- **Preview**: capturas de la implementación con la API simulada (Chromium headless), a 390×844 y 1440×900. Datos ficticios.

## Pantallas

| Archivo | Ruta | Qué muestra |
|---|---|---|
| `previews/agenda-dia-*.png` | `/panel/agenda?vista=dia&fecha=2026-11-27` | Atendido, ausente, dos pendientes, sobreturno junto a un turno, bloqueo, mediodía fuera de horario y aviso de pendientes |
| `previews/agenda-semana-*.png` | `/panel/agenda?vista=semana&fecha=2026-12-02` | Semana con sobreturno, bloqueo de media jornada, turno fuera de horario y fin de semana cerrado |
| `previews/turno-pendiente-*.png` | detalle de un turno | "¿Vino el paciente?" con Atendido y Ausente |
| `previews/nuevo-turno-busqueda-*.png` | modal | Búsqueda por apellido con dos resultados |
| `previews/nuevo-turno-409-*.png` | modal | Horario ocupado con "Cargar como sobreturno" |
| `previews/pacientes-busqueda-*.png` | `/panel/pacientes?q=Fern` | Resultados (tarjetas en el celular) |
| `previews/pacientes-ficha-*.png` | `/panel/pacientes?id=pa1` | Contacto, ausencias y turnos con su estado |
