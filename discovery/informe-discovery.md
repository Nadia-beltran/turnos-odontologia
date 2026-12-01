<div class="portada">

<p class="inst">Ingeniería en sistemas</p>

# Informe de Discovery

<p class="subtitulo">Sistema de gestión de turnos y agenda para consultorios odontológicos en Argentina</p>

<p class="producto">Estudio Sonrisa · SaaS multi-tenant de turnos odontológicos</p>

<p class="dato"><strong>Materia:</strong> Desarrollo de Software</p>
<p class="dato"><strong>Trabajo:</strong> Trabajo de Integración: del Discovery al primer Change, con Spec-Driven Development y Active Stack</p>

<p class="dato"><strong>Integrantes:</strong></p>

- Nadia Beltran, líder del grupo
- Noelia López
- Juan Ignacio Canales
- Guadalupe Santibáñez
- Melanie Ochoa

<p class="dato"><strong>Fecha:</strong> 1 de diciembre de 2026</p>
<p class="dato"><strong>Repositorio:</strong> https://github.com/Nadia-beltran/turnos-odontologia</p>

</div>

## Resumen ejecutivo

**Qué se investigó.** Se relevaron 18 sistemas de gestión de turnos y agenda con uso odontológico, priorizando el mercado argentino, luego Latinoamérica y, por último, referencias internacionales. Las fuentes fueron sitios oficiales, páginas de precios y centros de ayuda de cada proveedor, consultados el 28/11/2026. No se hicieron demos ni pruebas con cuentas. Cada funcionalidad se clasificó como **comprobada** (se ve en una tabla de planes, una demo pública, un *mockup* rotulado o un artículo de ayuda), **declarada** (afirmación comercial del proveedor sin demostración) o **no evidenciada** (no aparece en las páginas leídas). Otros sistemas se identificaron pero no se pudieron evaluar (ver Anexo 1). Doctoralia Argentina queda como revisión manual prioritaria.

**Principales hallazgos.**

- **No hay un líder que cubra todo el mercado argentino.** Ningún sistema supera 4,10 sobre 5 en la matriz ponderada. El mejor puntaje es de DentalSoft (4,10), seguido por Dentalink (3,90) y AgendaPro (3,70).
- **El mercado se divide en dos perfiles.** Los sistemas fuertes en el canal del paciente (AgendaPro, Turnito) son débiles en la parte clínica. Los fuertes en clínica (Dentalink, Doctocliq, Curve) tienen integraciones locales parciales o caras.
- **La agenda básica ya es estándar:** agenda multiprofesional en la nube, link de reserva, recordatorio por WhatsApp, historia clínica con odontograma, presupuestos, caja, roles y prueba gratuita.
- **Vacíos del mercado argentino:** ningún producto argentino evidencia una **lista de espera** que reaproveche los turnos cancelados. Tampoco se evidencia facturación ARCA nativa y demostrada, ni un flujo que integre turnos, obras sociales y cobro. La agenda por sillón con prevención de solapamientos es rara. El cumplimiento normativo casi no se declara: ningún producto menciona la Ley 27.706. Los costos de WhatsApp son poco transparentes.
- **Piso de precio:** Turnito y DentalSoft ofrecen planes gratuitos, y eso fija el piso de precio del mercado.

**MVP recomendado.**

- **Imprescindible:** agenda diaria y semanal por profesional y por sillón, con duración por prestación, bloqueos, prevención de solapamientos y sobreturno explícito; reserva online por link sin cuenta; recordatorio con confirmación, cancelación y reprogramación; registro de asistencia y reporte de ausentismo; ficha básica con odontograma; roles con auditoría; exportación completa de datos.
- **Diferenciador:** lista de espera que ofrece automáticamente el turno liberado, seña opcional con Mercado Pago, recall según la prestación, precio transparente y captura de obra social al reservar.
- **Para etapas posteriores:** facturación ARCA, liquidación con obras sociales, periodontograma e imágenes, caja y honorarios, asistente de IA, multisede, campañas, telemedicina y API pública.

---

## Método y convenciones

**Ámbito:** Argentina (prioridad 1), Latinoamérica (prioridad 2) y referencias internacionales (prioridad 3).
**Fecha de consulta de todas las fuentes:** 28 de noviembre de 2026. La verificación personal de fuentes se hizo el 30/11 y 01/12/2026.
**Método:** lectura de sitios oficiales, páginas de precios y centros de ayuda de cada proveedor. No se realizaron demos ni pruebas con cuentas.

- **Comprobado (C):** la función aparece descrita con detalle operativo, en una tabla de planes, en una demo pública, en una captura o *mockup* rotulado, o en un artículo del centro de ayuda.
- **Declarado (D):** afirmación comercial del proveedor sin demostración visible (cifras de clientes, porcentajes de reducción de ausentismo, cumplimiento normativo, "24/7").
- **No evidenciado (NE):** la función no aparece en las páginas oficiales leídas. Esto **no prueba** que no exista: solo indica que no está demostrada públicamente.
- Los precios en pesos argentinos (ARS) cambian con frecuencia. Valen únicamente para la fecha de consulta.
- Las reseñas de usuarios no se verificaron de forma independiente. Las calificaciones citadas son las que publica el propio proveedor.
- Limitaciones de cobertura (ver Anexo 1): algunos sitios generan su contenido con JavaScript y no se pudieron leer (ZYRA, Reservo, buena parte de OdontoApp). Doctoralia Argentina rechazó la conexión. Ninguno de estos sistemas recibe puntaje sustantivo, y **deben revisarse manualmente**, en especial Doctoralia, por su peso como marketplace de pacientes en Argentina.

El relevamiento y la redacción inicial se hicieron con un agente de IA (Claude, mediante la skill discovery-research de Active Stack). El grupo revisó el contenido, verificó personalmente 5 fuentes y corrigió los errores encontrados (ver Verificación de fuentes).

---

<div class="horizontal">

## A. Tabla comparativa (18 sistemas, ordenados por relevancia para Argentina)

Abreviaturas: **C** = comprobado · **D** = declarado · **NE** = no evidenciado · **+** = complemento pago · **OS** = obras sociales y prepagas · **MP** = Mercado Pago · **GCal** = Google Calendar. La URL de cada fila es la fuente principal; el resto de las fuentes por sistema figura en Referencias. Todas las fuentes se consultaron el 28/11/2026. La columna "Proveedor" se completó el 01/12/2026 con la empresa que figura en el pie de página, los términos y condiciones o la política de privacidad del sitio oficial de cada sistema. Cuando esas páginas solo nombran la marca, se consigna "No evidenciado".

| # | Sistema (país) | Proveedor | Segmento / modalidad | Agenda | Turnos digitales | Automatización | Clínica | Administración | Integraciones | Seguridad / cumplimiento | Precio publicado | Fuente y fecha |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | **DentalSoft** (AR) | No evidenciado (el pie, los términos y la privacidad solo nombran la marca) | Consultorio y clínica; nube | Diaria, semanal y mensual; multiprofesional; multisucursal; bloqueos y feriados; sobreturnos con **detección de solapamiento** (C). Sillones: NE | Reserva online en 4 pasos con reconocimiento por DNI y filtro por OS; web propia; confirmar o cancelar desde WhatsApp (C, *mockup*); recepcionista IA por WhatsApp en Pro (D) | Recordatorios por WhatsApp y correo (automáticos solo en Pro); análisis de ausentismo; campañas de recuperación (C) | Odontograma FDI con 18 estados e historial; plan de tratamiento; presupuestos aprobables por link; ortodoncia; consentimientos (C). Periodontograma: NE | Caja con cierre diario; MP; señas (Pro); cobertura de OS; liquidaciones; reportes (C). ARCA: NE | GCal, MP, WhatsApp (C). API: NE | Respaldo y exportación a PDF, Excel y CSV (C). Normativa: NE | Gratis (50 turnos/mes por 3 meses); Gestión $30.000/mes; Pro $60.000/mes para 1 profesional ($70.000 para 2; escalonado, no por profesional); WhatsApp: USD 0,026 por mensaje, **cobrado por Meta**, no por DentalSoft | dentalsoft.com.ar · 28/11/2026 (verificada 30/11 y 01/12/2026) |
| 2 | **Dentalink** (CL, con módulo AR) | Engenis SpA (Santiago de Chile) | Consultorio, clínica y cadena; nube | Multiprofesional y multicentro (C). Vistas, sillones y solapamientos: NE | Reserva online; turnos por WhatsApp; Contact Center IA que da, confirma, reprograma y cancela turnos (+, C) | Recordatorios y confirmaciones por WhatsApp; tareas de control; correo masivo; NPS (C, según plan) | Historia clínica; **odontograma y periodontograma**; imágenes; presupuestos; análisis de radiografías con IA (+) (C) | Caja y cobros; OS con conciliación (ayuda AR); cálculo de pago a odontólogos; reportes (C). ARCA y MP: NE | API (+); firma de documentos (+); receta electrónica AR (+) (C) | AWS; ISO 27001, HIPAA y respaldos diarios (D); exportación (D) | **No publicado** (cotización). Contact Center IA desde USD 50/mes | softwaredentalink.com/ar · 28/11/2026 |
| 3 | **AgendaPro** (LatAm, con oferta AR) | AgendaPro Inc | Multirubro con vertical dental; nube y app | Por odontólogo, práctica y **sillón**; duración por práctica (C). Bloqueos y solapamientos: NE | Reserva online 24/7, link, Google Reserve y marketplace; IA en WhatsApp, Instagram y Messenger que agenda, reagenda y cancela (C, *mockup*) | Recordatorios por WhatsApp; recuperación de inasistencias; reactivación de pacientes; campañas (C, plan Pro IA) | Ficha con anamnesis y firma electrónica; presupuestos; tratamientos (C). **Odontograma solo como archivo adjunto**. Periodontograma: NE | Caja multisede; **señas**; MP con cuotas; honorarios; reportes (C). OS: NE. Facturación: "próximamente" | Número de WhatsApp propio, GCal, MP, API a USD 200/mes (C) | Cifrado y respaldos (D); alineación con Leyes 25.326 y 26.529 (D) | $9.900 a $129.900/mes IVA incl.; prueba de 14 días sin tarjeta; extras de WhatsApp, IA y API | agendapro.com/ar/planes · 28/11/2026 |
| 4 | **ixi** (AR, generalista) | ixi SAS (CUIT 30-71935352-1) | Profesionales de salud, odontología incluida; web y app | Recurrencia, bloqueos, sobreturnos con huecos calculados, varias sedes (C). Sillones: NE | Link 24/7 con elección de sede y servicio; reprogramar respondiendo el WhatsApp; agente IA con confirmación (C, *mockup*) | Recordatorios por WhatsApp (pago por mensaje) (C). Recall: NE | HCE **firmada e inmutable**; SNOMED CT y CIE-10; recetas con CUIR (C). **Odontograma: NE** | Cobro por MP sin comisión de ixi; pago para confirmar el turno; aranceles por cobertura; reporte "a liquidar" (C) | GCal bidireccional, MP, WhatsApp (C). Declara no usar firma digital certificada | **Auditoría de cambios y de lecturas**; huella criptográfica encadenada; Ley 26.529 (D); insignia del registro de bases de datos de la AAIP | $16.000 + IVA por profesional por mes, **cobrado solo si ese mes registra 10 turnos o más**; WhatsApp $45 + IVA por mensaje | ixi.ar · 28/11/2026 |
| 5 | **OCLÜ** (AR/ES) | No evidenciado (el pie, los términos y la privacidad solo nombran la marca) | Consultorio y clínica; web y app iOS/Android | Día, semana y mes; **boxes por plan** (1 a 3); tope de profesionales por plan (C) | Autoagenda por link (+); recordatorios y reprogramación por WhatsApp con botones (+) (C) | Recordatorios por correo; WhatsApp (+) (C). Campañas: solo figura en el menú | Odontograma y periodontograma (este con carga por voz +); visor DICOM (+); formulario del paciente con antecedentes y firma (C) | Tesorería, honorarios, stock, laboratorio y seguros (solo nombres de módulos); facturación ARCA (+, D) | API REST (+), ARCA (+), DICOM (+) (D) | Registro de cambios; permisos por puesto; respaldos (D) | $35.000 a $80.000 + IVA/mes (o USD 25 a 56); complementos sin precio | oclucrm.com · 28/11/2026 |
| 6 | **DentalTec** (AR) | Tándem Digital (indirecto: figura en metadatos, correo de soporte y LinkedIn del sitio, no en el pie ni en los términos) | Odontólogos, círculos, federaciones y OS; web | Turnos por odontólogo con intervalos; secretaria con todas las agendas (C) | **Sin reserva online evidenciada**; confirmación por WhatsApp (C, *mockup*) | Recordatorio por WhatsApp al crear el turno (D) | Historia clínica; odontograma; CIE-10; imágenes (D, con video) | **Validación de prácticas con OS en tiempo real**; liquidaciones; facturación ARCA (todo D) | WhatsApp "oficial"; web services de OS (D) | 10 roles; auditoría; JWT y bcrypt; respaldos (D) | Precio por odontólogo no publicado; paquetes de WhatsApp de USD 9 a 48 | web.dentaltec.com.ar · 28/11/2026 |
| 7 | **Odonto.ar** (AR, Córdoba) | Odonto.ar (Córdoba), según su política de privacidad; razón social no evidenciada | Profesional solo a clínica de 10 personas; web | Día, semana y mes; agenda de equipo; **duración por motivo** (C, demo) | Link público de reserva (C, demo); reglas configurables de anticipación, cancelación y reprogramación (D) | Recordatorios semi automáticos por WhatsApp (D, demo) | **Odontograma interactivo** con estados y registro de autor y fecha; HC; radiografías; presupuestos; nomenclador (C, demo) | Reportes de facturación, cancelaciones y cobros por OS (C, demo); cálculo de la parte de la OS y del paciente (C); importación desde Excel | Inicio de sesión con Google | Supabase con cifrado; RLS; roles (D, política); cita la Ley 25.326 y a la AAIP (C, política) | USD 29, 49 y 99/mes pagados en ARS por MP; prueba de 30 días sin tarjeta | odonto.ar · 28/11/2026 (verificada 01/12/2026) |
| 8 | **Turnito** (AR, generalista) | Grupo Vansur (figura como desarrollador; la denominación legal es Turnito) | Centros médicos y clínicas; web | Agenda por profesional; recepción ve todas; turnos recurrentes (C) | Link compartible; paciente sin cuenta; confirmar o cancelar por WhatsApp; **la seña bloquea el horario recién al acreditarse** (C) | Recordatorios por WhatsApp con cupo por plan (C) | Ficha básica (Pro). Odontograma: NE | Cobros por MP, PayPal y transferencia; señas; métricas (C) | MP, PayPal, GCal, Meet; API y MCP solo en Enterprise (C) | NE | **Gratis sin vencimiento** (100 reservas/mes; 5 % de comisión sobre cobros online); Plus $12.700, Advance $25.900 y Pro $44.500/mes IVA incl., con Argentina elegida en el selector de país | turnito.app/planes · 28/11/2026 (verificada 30/11/2026) |
| 9 | **DENTQ** (AR) | DosNubesMedia | Consultorio y clínica; web | Sala de espera en tiempo real; sincronización con GCal (D) | NE | NE | Odontograma FDI de adulto y pediátrico; HC con radiografías (D) | Métricas de recaudación (D) | GCal | Roles (D) | $25.000, $75.000 y $187.000/mes; 30 días de prueba con tarjeta | dosnubesmedia.com/dentiq · 28/11/2026 |
| 10 | **OdontoGRAMA** (AR) | No evidenciado (el pie nombra a una persona física; el sitio no tiene términos ni política de privacidad) | Consultorio; nube | Agendas personalizables con control de asistencia (D) | NE | NE | Ficha con imágenes y tratamientos (D) | Caja, cuentas corrientes, facturación a OS y prepagas (D) | NE | Respaldo (D) | "Gratis" sin condiciones claras | odontograma.com.ar · 28/11/2026 |
| 11 | **OdontoApp** (AR) | Sovil (según su política de privacidad) | Odontólogos y clínicas; nube | El sitio no cargó su contenido | NE | Recordatorios por WhatsApp (en la política de privacidad) | Odontograma (solo mención) | NE | WhatsApp | Ley 25.326 y cifrado en tránsito (C, política) | NE. **Evidencia insuficiente** | odontoapp.com.ar · 28/11/2026 |
| 12 | **Doctocliq** (PE) | No evidenciado (el pie no nombra empresa; los términos y la privacidad solo nombran la marca) | Odontología y otras especialidades; nube y app | Por consultorio y por doctor; agendas agrupadas (C) | Reserva online en todos los planes; confirmación por WhatsApp; IA "Soyla" 24/7 (+) (C) | Recordatorios por WhatsApp con cupo; campañas (+) (C) | Anamnesis; **odontograma y periodontograma**; presupuesto por fases; consentimiento con firma (C) | Caja y multicajas; comisiones; inventario; laboratorio (C). Facturación sin Argentina | WhatsApp API (+), importación desde GCal (C) | Permisos por rol (C) | Gratis (30 citas/mes); USD 19 a 49/mes. **Argentina no figura entre sus países** | doctocliq.com · 28/11/2026 |
| 13 | **Dentidesk** (CL) | No evidenciado (el pie solo nombra la marca; el sitio no tiene términos ni política de privacidad) | Clínica dental, universidades y sindicatos; web y app | Duración configurable; feriados que bloquean (C) | Botón de reserva online; confirmar o anular por correo (C). WhatsApp: "próximamente" | Recordatorios de control y cumpleaños por correo (C) | Anamnesis; odontograma; fichas por especialidad; presupuestos detallados; consentimientos (C) | Egresos; morosos; liquidación por producción (C). Facturación solo SII de Chile | SII (Chile) | Permisos (C) | Prueba de 15 días (D); precios NE | dentidesk.com · 28/11/2026 |
| 14 | **Clinicorp** (BR) | No evidenciado (el pie y la privacidad solo nombran la marca) | Odontología y franquicias; nube y app | Agenda inteligente; reportes de faltas (C) | Reserva online; *check-in* con QR; agentes IA por WhatsApp (C) | Confirmación por WhatsApp, SMS y correo; alerta de retorno; cobranza (C) | Anamnesis; odontograma; ortodoncia y alineadores; presupuestos; planes; integración con centros de radiología (C) | Caja, Pix, NFS-e, comisiones (C), todo orientado a Brasil | Radiología, certificado digital (C) | LGPD; cifrado (D) | R$ 159,90 a 468,90/mes más implementación. **Sin oferta para Argentina** | clinicorp.com · 28/11/2026 |
| 15 | **Clinic Cloud** (ES, Doctoralia) | Doctoralia España SL · Doctoralia Internet S.L. | Clínicas médicas, con módulo dental; nube | Multiprofesional y multisede (C) | Reserva 24/7 a través de Doctoralia (C) | Recordatorios por WhatsApp, SMS y correo (D; el SMS figura como extra) | Odontograma y periodontograma (plan Max); notas con IA; consentimientos (C) | Facturación de España (Verifactu); liquidaciones (C) | Doctoralia (C) | RGPD certificado; ISO 27001 (D) | 29 a 79 €/mes + IVA. Sin oferta para Argentina | clinic-cloud.com · 28/11/2026 |
| 16 | **Dentally** (UK, Henry Schein One) | Henry Schein One UK LTD | Independientes y multisede; nube | Agenda; **lista de espera; relleno de huecos de último momento** (D) | Reserva online en el portal (planes superiores) | Recordatorios y confirmaciones automáticas (D) | *Charting*; notas con IA; imágenes con IA; formularios digitales (D) | Reportes (D) | *Marketplace* de socios; portal para desarrolladores | **AWS, 2FA, restricción por IP, registro de auditoría, 5 roles** (página de seguridad) | £134 a £1.021/mes. Sin oferta para Argentina | dentally.com · 28/11/2026 |
| 17 | **Curve Dental** (US/CA) | CD Newco, LLC | Independientes y DSO; nube | Módulo *scheduling* (D) | Reserva online; IA "Quinn" (D) | Recordatorios por SMS y correo; campañas; *recare* (C, tabla de planes) | *Charting*, periodontograma, planes de tratamiento, imágenes, formularios (C, módulos) | Seguros, pagos, membresías (C) | Socios de integración | HIPAA (D); respaldo continuo (D) | No publicado. Solo EE. UU. y Canadá | curvedental.com · 28/11/2026 |
| 18 | **Open Dental** (US) | Open Dental Software (razón social no evidenciada) | Cualquier tamaño; autoalojado (con nube opcional) | Bloqueos; configuración de agenda (C) | Web Sched para pacientes nuevos y existentes, para recall y **ASAP (relleno de huecos)** (C, tarifas) | eConfirmations, texting, correo masivo (C) | Odontograma gráfico; formularios digitales; análisis de imágenes con IA (+) (C) | Portal de pagos; consultas propias (C) | Cientos de *bridges*; *clearinghouses* (D) | NE | USD 89/mes por sede para "otros países" + eServices | opendental.com · 28/11/2026 |

</div>

### Fichas: fortalezas, limitaciones y evidencia de adopción

| Sistema | Fortalezas evidentes | Limitaciones evidentes | Adopción publicada (siempre declarada por el proveedor) |
|---|---|---|---|
| DentalSoft | Es el ciclo de turnos más completo y **mejor demostrado** del mercado local. Precio publicado y plan gratuito. | No muestra facturación ARCA ni periodontograma. El precio aumenta en forma escalonada según la cantidad de profesionales. WhatsApp automático solo en Pro, con costo por mensaje que cobra Meta. No migra historias clínicas. | 11 reseñas en Google (5,0) |
| Dentalink | Profundidad clínica (perio, IA sobre radiografías), módulo específico para Argentina con OS, escala regional. | **Sin precios publicados**. Muchas funciones son complementos pagos. ARCA y MP no evidenciados. | +15.000 clientes; +20 países |
| AgendaPro | El mejor canal digital del paciente: IA multicanal, señas, Google Reserve. Precios en ARS publicados. | **Sin odontograma nativo**. Sin OS. Precios contradictorios entre páginas. Las funciones de IA se concentran en el plan más caro. | +30.000 negocios; +1.200 reseñas (4,8) |
| ixi | Diseño de cumplimiento normativo superior (HCE inmutable, auditoría de lecturas, Ley 26.529). Precio alineado al uso real. | No es odontológico: no tiene odontograma ni presupuestos dentales. Solo publica sus páginas de inicio. | NE |
| OCLÜ | Agenda por boxes, API, ARCA, DICOM, carga clínica por voz. | Casi todo lo diferencial son **complementos sin precio publicado**. Muchos módulos aparecen solo como nombre en el menú. | "Clientes en LATAM" sin cifras |
| DentalTec | Foco institucional en OS y federaciones odontológicas: validación y liquidaciones. | Sin reserva online. Precio del software no publicado. Casi todo es declarado. | +2.000 profesionales; +30 instituciones |
| Odonto.ar | Demo pública interactiva. Odontograma con trazabilidad. Seguridad declarada en su política (RLS, cifrado). | Recordatorios por WhatsApp solo declarados (semi automáticos). Facturación electrónica no evidenciada. Producto joven: política de septiembre de 2026. | NE |
| Turnito | Reserva sin fricción: sin cuenta y con seña que bloquea el horario. Plan gratuito. | No es odontológico: sin odontograma, caja ni OS. El plan gratuito tiene límites (100 reservas/mes, 3 agendas, 1 servicio por agenda) y no incluye recordatorios automáticos. | "N.º 1 de Argentina"; 171 reseñas en Google (4,8) |
| DENTQ | Odontograma pediátrico; sincronización con GCal. | Sin reserva ni recordatorios evidenciados. Prueba con tarjeta. | NE |
| OdontoGRAMA | Caja y facturación a OS. | Sitio desactualizado (© 2023). Sin precios claros. Poca evidencia. | NE |
| OdontoApp | Cita la Ley 25.326 en su política de privacidad. | No fue posible verificar sus funciones. | +100 profesionales |
| Doctocliq | Relación precio/función muy buena; periodontograma y presupuesto por fases en planes baratos. | **No opera en Argentina** (ni facturación ni pagos). | +6.500 profesionales |
| Dentidesk | Ficha clínica muy completa por especialidad. | Recordatorios solo por correo; WhatsApp "próximamente"; orientado a Chile. | NE |
| Clinicorp | Referencia regional en integración con radiología, agentes IA y cobranza. | Exclusivo de Brasil. | +32.000 clínicas en Brasil |
| Clinic Cloud | Cumplimiento normativo certificado; integración con marketplace de pacientes. | Exclusivo de España. Odontograma solo en el plan superior. | +12.000 doctores |
| Dentally | Lista de espera y relleno de huecos; seguridad bien documentada. | Exclusivo del Reino Unido y Commonwealth; precio alto. | Sin cifras |
| Curve Dental | Ciclo clínico completo en la nube. | Exclusivo de EE. UU. y Canadá; sin precios. | +100.000 usuarios; +6.000 sedes |
| Open Dental | Web Sched ASAP y recall; precios totalmente desglosados. | Autoalojado; en inglés; ecosistema estadounidense. | NE |

---

## B. Matriz de puntuación ponderada (0 a 5)

**Pesos**: T = turnos y automatización (25 %) · C = clínica odontológica (20 %) · I = integraciones locales y WhatsApp (15 %) · A = administración, cobros y facturación (15 %) · P = experiencia del paciente (10 %) · S = seguridad, exportación y trazabilidad (10 %) · $ = precio y facilidad de adopción (5 %).

**Nota metodológica.** Se puntúa la **evidencia pública**, no el producto real. Lo declarado puntúa menos que lo comprobado, y lo no evidenciado puntúa cero o cerca de cero. "I" y "A" se evalúan según su **aplicabilidad en Argentina**: una integración fiscal brasileña no suma en I. El total es la suma de cada nota multiplicada por su peso.

**Escala inferida a partir de las puntuaciones asignadas.** El informe original no definió qué significa cada nota. Esta escala se reconstruyó después, comparando las notas asignadas con la evidencia de la tabla A. Describe el criterio que se aplicó en la práctica; no es una regla fijada de antemano. Ninguna nota se modificó.

| Nota | Qué tienen en común los sistemas con esa nota |
|---|---|
| 5 | El criterio está cubierto de forma completa y la evidencia es comprobada |
| 4 | Está comprobado, pero falta un componente o una parte es declarada o un complemento pago |
| 3 | Cobertura parcial, o mayormente declarada |
| 2 | Evidencia mínima, o funciones que no aplican a Argentina |
| 1 | Solo una mención o declaración aislada, o no evidenciado |
| 0 | No hay ninguna evidencia del criterio |

**Por criterio (qué tienen en común los 5, los 3 y los 0):**

| Criterio | 5 | 3 | 0 |
|---|---|---|---|
| **T** Turnos y automatización | DentalSoft, AgendaPro, Clinicorp: reserva online, recordatorios automáticos por WhatsApp, confirmación o cancelación desde el mensaje y campañas de recuperación, todo comprobado | OCLÜ, Odonto.ar, Clinic Cloud, Dentidesk: reserva online, pero recordatorios no evidenciados, declarados, solo por correo o como complemento | Ninguno |
| **C** Clínica odontológica | Dentalink, Doctocliq, Curve: odontograma, periodontograma y presupuestos o planes de tratamiento, comprobados | DentalTec, DENTQ: odontograma e historia clínica solo declarados | Ninguno |
| **I** Integraciones locales y WhatsApp | Ningún sistema recibió 5. Con las notas asignadas no se puede saber qué se exigía | DentalSoft, Dentalink, ixi, Turnito: WhatsApp y Mercado Pago o Google Calendar comprobados, sin ARCA | OdontoGRAMA: ninguna integración evidenciada |
| **A** Administración, cobros y facturación | Ningún sistema recibió 5. Con las notas asignadas no se puede saber qué se exigía | AgendaPro, Clinicorp, OCLÜ, ixi, OdontoGRAMA: caja o cobros con algún complemento, pero sin obras sociales o sin facturación argentina, o solo declarados | OdontoApp: no evidenciado |
| **P** Experiencia del paciente | DentalSoft, AgendaPro: reserva online y autogestión del turno desde WhatsApp, comprobadas | OCLÜ, Doctocliq, Curve, Odonto.ar, Clinic Cloud, Open Dental: reserva online con autogestión limitada, como complemento o declarada | OdontoGRAMA, OdontoApp: ninguna función para el paciente evidenciada |
| **S** Seguridad, exportación y trazabilidad | ixi, Dentally: auditoría documentada (de lecturas en ixi; registro de auditoría, 2FA y roles en Dentally) | DentalSoft, AgendaPro, Clinicorp, OCLÜ, Curve: exportación o respaldo comprobados, o seguridad solo declarada | Ninguno (los no evidenciados recibieron 1) |
| **$** Precio y facilidad de adopción | Doctocliq, ixi, Turnito: plan gratuito o cobro según el uso, con precios publicados | OCLÜ, Clinic Cloud, Open Dental, OdontoGRAMA: precio publicado, pero con complementos sin precio o condiciones poco claras | OdontoApp: precio no evidenciado |

**Inconsistencias detectadas al reconstruir la escala** (las notas no se modificaron):

- **S:** Doctocliq y Dentidesk tienen la misma evidencia ("permisos por rol", comprobado), pero Doctocliq recibió 2 y Dentidesk 1.
- **S:** "no evidenciado" se puntuó con 1 (Open Dental, Turnito), no con 0.
- **$:** Dentally publica su precio y aun así recibió 1, igual que los sistemas que no lo publican (Dentalink, Curve). Por lo visto, el 1 refleja el precio alto y que no se vende en Argentina, no que falte el dato.
- **T (Odonto.ar):** la nota se asignó cuando sus recordatorios figuraban como "no evidenciados". La verificación del 01/12/2026 mostró que están declarados, pero la nota se dejó como estaba.

| Sistema | T | C | I | A | P | S | $ | **Total** |
|---|---|---|---|---|---|---|---|---|
| DentalSoft | 5 | 4 | 3 | 4 | 5 | 3 | 4 | **4,10** |
| Dentalink | 4 | 5 | 3 | 4 | 4 | 4 | 1 | **3,90** |
| AgendaPro | 5 | 2 | 4 | 3 | 5 | 3 | 4 | **3,70** |
| Clinicorp (BR) | 5 | 4 | 2 | 3 | 4 | 3 | 2 | **3,60** |
| OCLÜ | 3 | 4 | 4 | 3 | 3 | 3 | 3 | **3,35** |
| Doctocliq (PE) | 4 | 5 | 2 | 2 | 3 | 2 | 5 | **3,35** |
| ixi | 4 | 1 | 3 | 3 | 4 | 5 | 5 | **3,25** |
| Dentally (UK) | 4 | 4 | 1 | 2 | 4 | 5 | 1 | **3,20** |
| Curve Dental (US) | 4 | 5 | 1 | 2 | 3 | 3 | 1 | **3,10** |
| DentalTec | 2 | 3 | 4 | 4 | 2 | 4 | 2 | **3,00** |
| Odonto.ar | 3 | 4 | 1 | 2 | 3 | 4 | 4 | **2,90** |
| Clinic Cloud (ES) | 3 | 4 | 1 | 2 | 3 | 4 | 3 | **2,85** |
| Open Dental (US) | 4 | 4 | 1 | 2 | 3 | 1 | 3 | **2,80** |
| Turnito | 4 | 1 | 3 | 2 | 4 | 1 | 5 | **2,70** |
| Dentidesk (CL) | 3 | 4 | 1 | 2 | 2 | 1 | 2 | **2,40** |
| DENTQ | 1 | 3 | 1 | 1 | 1 | 1 | 4 | **1,55** |
| OdontoGRAMA | 1 | 2 | 0 | 3 | 0 | 1 | 3 | **1,35** |
| OdontoApp | 1 | 1 | 1 | 0 | 0 | 2 | 0 | **0,80** (evidencia insuficiente) |

**Lectura crítica**:

- Ningún sistema supera 4,1. No hay un líder que cubra todo el mercado argentino.
- Las puntuaciones altas se reparten entre dos perfiles:
  - **Canal del paciente** (AgendaPro, Turnito): muy buenos en turnos, débiles en la parte clínica.
  - **Clínicos** (Dentalink, Doctocliq, Curve): fuertes en clínica, con integraciones locales parciales o caras.
- Los sistemas extranjeros puntúan alto en T y C, pero no son opciones reales en Argentina. Sirven como referencia de funciones, no como competencia directa.

---

## C. Análisis competitivo

### C.1 Funcionalidades que ya son estándar de mercado

Las comprueban la mayoría de los sistemas locales relevantes. **No diferencian**: su ausencia descalifica.

- Agenda multiprofesional en la nube, accesible desde el celular.
- Link de reserva online para el paciente.
- Recordatorio de turno por WhatsApp, con confirmación o cancelación desde el mensaje.
- Historia clínica digital con odontograma.
- Presupuestos.
- Caja o registro básico de cobros.
- Reportes de ocupación y recaudación.
- Roles y permisos.
- Prueba gratuita.

### C.2 Diferenciadores reales (comprobados en 1 a 3 productos)

| Diferenciador | Quién lo demuestra | Observación |
|---|---|---|
| Detección automática de solapamientos y sobreturno explícito | DentalSoft; ixi (huecos calculados) | Poco frecuente pese a ser clave en odontología |
| Agenda por **sillón o box** además de por profesional | AgendaPro, OCLÜ | Crítico para clínicas con más profesionales que sillones |
| Duración por prestación (no por profesional) | AgendaPro, Odonto.ar | Evita turnos de 30 minutos genéricos |
| **Seña que bloquea el horario solo al acreditarse** | Turnito; señas también en AgendaPro y DentalSoft Pro | Ataca directamente el ausentismo |
| Presupuesto compartible y **aprobable por link** | DentalSoft | Mejora la conversión de tratamientos |
| IA conversacional en WhatsApp que agenda y reprograma | AgendaPro, Dentalink (+), DentalSoft Pro, ixi | Cada vez más común, pero siempre en el plan caro o como complemento |
| HCE inmutable con auditoría de **lecturas** | ixi | Diseño alineado con la Ley 26.529 |
| Validación de prácticas con OS en tiempo real | DentalTec (declarado) | Alto valor para el prestador; no demostrado |
| Lista de espera con relleno automático de huecos | Dentally, Open Dental (ASAP) | **No evidenciado en ningún producto argentino** |

### C.3 Vacíos frecuentes del mercado argentino

1. **Lista de espera y reaprovechamiento de cancelaciones**: no está evidenciada en ningún sistema argentino. Un turno cancelado hoy queda vacío.
2. **Facturación ARCA nativa y demostrada**: solo aparece como complemento sin precio (OCLÜ) o como afirmación (DentalTec). Dentalink, AgendaPro y DentalSoft no la evidencian.
3. **Turnos, OS y cobro integrados en un mismo flujo**: quien es fuerte en OS (DentalTec) no ofrece reserva online. Quien es fuerte en reserva (AgendaPro, Turnito) no maneja OS.
4. **Agenda por recurso físico** (sillón o box) con duración por prestación: rara, y casi nunca combinada con prevención de solapamientos.
5. **Cumplimiento normativo declarado**: solo ixi nombra la Ley 26.529 y solo Odonto.ar y OdontoApp citan la Ley 25.326. **Ningún producto menciona la Ley 27.706** (historia clínica electrónica).
6. **Costos opacos de WhatsApp**: el costo por mensaje se traslada al consultorio (en DentalSoft, USD 0,026 por mensaje que cobra Meta; en ixi, $45 + IVA; en AgendaPro y OCLÜ, "lo cobra Meta"). El costo final es difícil de prever.
7. **Precios no publicados** en jugadores relevantes (Dentalink, DentalTec y la mayoría de los complementos de OCLÜ).
8. **Migración clínica**: DentalSoft aclara que no migra historias clínicas, odontogramas ni radiografías. La dificultad para cambiar de sistema es alta.
9. **Recall por tratamiento** (por ejemplo, control a los 6 meses tras una limpieza): solo aparece de forma genérica (campañas de reactivación). Casi ninguno lo vincula a la prestación realizada.

### C.4 Oportunidades de innovación

- **Agenda inteligente de recursos**: profesional, sillón y prestación con duración propia, prevención de solapamientos y sobreturno explícito y auditado.
- **Ciclo antiausentismo completo**: recordatorio, confirmación, seña opcional con MP según prestación, y lista de espera que ofrece el hueco liberado al siguiente paciente por WhatsApp.
- **Recall clínico**: controles periódicos generados por la prestación realizada, no por campañas genéricas.
- **Cumplimiento normativo como argumento de venta**: Leyes 25.326, 26.529 y 27.706 documentadas, registro de accesos, exportación completa y portabilidad de datos (reduce el temor a quedar atado al proveedor).
- **Precio transparente con WhatsApp incluido hasta un cupo** y sin complementos ocultos.
- **Autogestión del paciente**: reprogramar o cancelar dentro de reglas de anticipación, sin cuenta (DNI y teléfono).
- **OS en el turno**: plan y coseguro informados al reservar, con la liquidación a OS como etapa posterior.

---

## D. Recomendación final

### D.1 Cinco competidores prioritarios para analizar mediante demo

1. **DentalSoft**: es el estándar local del ciclo de turnos. Conviene verificar en vivo la detección de solapamientos, el reconocimiento por DNI y el flujo de confirmación por WhatsApp.
2. **Dentalink**: líder regional con módulo argentino. Conviene obtener precios reales y ver el funcionamiento de OS, conciliaciones y Contact Center IA.
3. **AgendaPro**: referencia de canal digital y señas. Conviene medir qué incluye cada plan y cuánto pesa en la práctica la falta de odontograma nativo.
4. **OCLÜ**: agenda por boxes, ARCA y API. Conviene comprobar qué existe de verdad detrás de los módulos y cuánto cuestan los complementos.
5. **DentalTec**: referencia en OS y federaciones. Conviene verificar la validación en tiempo real y si existe una forma de reserva online.

*Revisión manual obligatoria fuera de esta lista*: **Doctoralia Argentina** (marketplace de pacientes; el sitio no respondió durante la consulta).

### D.2 Tres productos de referencia para experiencia de usuario

1. **Turnito**: flujo de reserva del paciente sin cuenta y con seña que bloquea el horario.
2. **Odonto.ar**: odontograma interactivo con estados y trazabilidad; tiene demo pública evaluable sin registrarse.
3. **ixi**: agenda con huecos calculados, gestión del turno respondiendo el WhatsApp y transparencia de precio y cumplimiento.

> Advertencia: la experiencia de usuario se evaluó sobre demos públicas y *mockups*. Hay que confirmarla con uso real.

### D.3 MVP sugerido

**Imprescindibles (v1)**:

- Agenda diaria y semanal por profesional **y por sillón**, con duración por prestación, bloqueos y feriados, **prevención de solapamientos** y sobreturno explícito.
- Reserva online por link sin cuenta (DNI y teléfono), con reglas de anticipación.
- Recordatorio por WhatsApp con confirmación o cancelación desde el mensaje, y reprogramación autogestionada.
- Registro de asistencia y ausencias, con reporte de ausentismo.
- Ficha del paciente básica con odontograma (FDI, adulto y pediátrico) e historial de cambios.
- Roles: administrador, odontólogo y recepción, con registro de auditoría de cambios.
- Exportación completa de datos del paciente y de la agenda.

**Diferenciadores (v1 o v1.1)**:

- **Lista de espera** que ofrece automáticamente el turno liberado.
- **Seña opcional con Mercado Pago** por prestación.
- **Recall** generado según la prestación realizada.
- Precio transparente con cupo de WhatsApp incluido.
- Captura de OS y plan al reservar.

**Para etapas posteriores**:

- Facturación electrónica ARCA.
- Liquidación y validación con OS.
- Periodontograma, radiografías y DICOM.
- Presupuestos aprobables por link y planes de tratamiento.
- Caja y liquidación de honorarios.
- Asistente IA conversacional en WhatsApp.
- Multisede.
- Campañas de marketing.
- Telemedicina y API pública.

---

## Verificación de fuentes

**Responsable:** Noelia López.
**Fecha de verificación:** 30/11 y 01/12/2026.
**Método:** se abrió personalmente cada URL en el navegador y se comparó lo que afirmaba el informe con el contenido de la página. Se eligió una fuente de cada tipo.

### Resumen

| # | Fuente | Tipo | Resultado |
|---|---|---|---|
| 1 | DentalSoft: https://dentalsoft.com.ar/ | Sitio oficial | Respaldado, con 1 afirmación incorrecta y 1 atribución incorrecta corregidas |
| 2 | Turnito: https://turnito.app/planes/ | Página de precios | Respaldado, con precisiones |
| 3 | Dentalink: https://ayuda.softwaredentalink.com/es/collections/19196578-modulo-exclusivo-para-argentina | Centro de ayuda | Respaldado; comprobado con video oficial y página de planes |
| 4 | Odonto.ar: https://odonto.ar/demo | Demo pública | Comprobado, con 1 afirmación incorrecta corregida |
| 5 | Odonto.ar: https://odonto.ar/privacidad | Política de privacidad | Respaldado, con 1 corrección de clasificación |

### Fuente 1. DentalSoft, sitio oficial

- **URL:** https://dentalsoft.com.ar/
- **Tipo de fuente:** sitio oficial del proveedor
- **Fecha de consulta:** 30/11/2026. Fuente complementaria: sección "Suscripción" del panel de la demo (https://www.dentalsoft.com.ar/demo/panel), consultada el 01/12/2026

| Qué afirmaba el informe | Qué se encontró en la URL | Resultado |
|---|---|---|
| Plan gratuito de 3 meses, hasta 50 turnos por mes | Coincide | ✅ Respaldado |
| Plan Gestión a $30.000/mes | Coincide | ✅ Respaldado |
| Plan Pro a $60.000/mes **por profesional** | La página no dice "por profesional": tiene un selector de cantidad de profesionales. En la sección "Suscripción" de la demo, el Pro cuesta $60.000/mes "Para 1 profesional" y $70.000/mes "Para 2 profesionales" | ❌ Incorrecto: el precio es escalonado, no por profesional |
| Urgencias y sobreturnos con detección automática de solapamiento | "Urgencias y sobreturnos con detección automática de solapamiento" | ✅ Respaldado |
| Presupuestos aprobables por link y el resto de las funcionalidades listadas | Coincide | ✅ Respaldado |
| WhatsApp a USD 0,026 por mensaje, como costo de DentalSoft | El costo por recordatorio de WhatsApp lo cobra **Meta**, no DentalSoft. La sección "Suscripción" de la demo lo aclara: "Meta cobra 0,026 USD por cada mensaje de WhatsApp enviado" | ⚠️ Atribución incorrecta |

**Correcciones aplicadas:**

- Tabla A (fila 1), Fichas, C.3 (punto 6) y Anexo 2: el costo de USD 0,026 por mensaje se atribuye a Meta.
- Tabla A (fila 1) y Fichas: "Pro $60.000/mes por profesional" se reemplaza por "Pro $60.000/mes para 1 profesional ($70.000 para 2)".

**Hallazgos:**

- **Afirmación incorrecta:** el agente interpretó el selector de cantidad de profesionales como un precio "por profesional". Al mover el selector, el segundo profesional suma $10.000, no $60.000.
- **La página cambió:** al 01/12/2026, la sección de precios ya no figura en la página de inicio (sí figuraba el 30/11/2026). Por eso los precios se confirmaron en la sección "Suscripción" de la demo. Esto muestra por qué la fecha de consulta es obligatoria.


### Fuente 2. Turnito, página de precios

- **URL:** https://turnito.app/planes/
- **Tipo de fuente:** página de precios del proveedor
- **Fecha de consulta:** 30/11/2026

| Qué afirmaba el informe | Qué se encontró en la URL | Resultado |
|---|---|---|
| Plan gratuito sin vencimiento | "Gratis sin límite de tiempo" | ✅ Respaldado |
| 5 % de comisión en el plan gratuito | "5% de comisión por cobro". Según las preguntas frecuentes, se aplica solo a los cobros online hechos a través de Turnito | ✅ Respaldado, con precisión |
| Planes pagos de $12.700 a $44.500/mes, IVA incluido | Con Argentina elegida en el selector de país: Plus $10.500 + IVA = $12.700; Advance $21.400 + IVA = $25.900; Pro $36.800 + IVA = $44.500. Sin país elegido, la página muestra USD 8, 18 y 30/mes | ✅ Respaldado, con advertencia |
| Cupo de WhatsApp de 30, 100 o 250 mensajes/mes según el plan | Plus 30, Advance 100, Pro 250 | ✅ Respaldado |
| Ficha básica solo en el plan Pro | "Ficha e historial de clientes" solo en Pro | ✅ Respaldado |
| API y MCP solo en Enterprise | "API (acceso anticipado) y servidor MCP", en el plan Enterprise | ✅ Respaldado, con precisión |
| La seña bloquea el horario recién al acreditarse | Preguntas frecuentes: el horario queda bloqueado cuando entra el pago | ✅ Respaldado |

**Hallazgos:**

- No se encontraron afirmaciones falsas.
- El precio publicado **depende del país elegido en el selector**. Quien abra la URL desde otra región ve los precios en dólares y podría pensar que el dato del informe es incorrecto.
- El informe **omitía información relevante**: los límites del plan gratuito (100 reservas/mes, 3 agendas, 1 servicio por agenda), que ese plan no incluye recordatorios automáticos, y que la comisión baja según el plan (3,5 %, 1 % y 0 %).

**Corrección aplicada** (tabla A, fila 8, y Fichas): se agregaron los tres precios con IVA, la aclaración del selector de país y los límites del plan gratuito.


### Fuente 3. Dentalink, centro de ayuda (módulo para Argentina)

- **URL:** https://ayuda.softwaredentalink.com/es/collections/19196578-modulo-exclusivo-para-argentina
- **Tipo de fuente:** centro de ayuda del proveedor (artículos con video oficial)
- **Fecha de consulta:** 30/11/2026 y 01/12/2026 (fuente complementaria: página de planes, 01/12/2026)

| Qué afirmaba el informe | Qué se encontró en la URL | Resultado |
|---|---|---|
| Módulo exclusivo para Argentina con obras sociales | Colección "Módulo exclusivo para Argentina" con 4 artículos. Dos tratan de obras sociales: "¿Como crear una obra social?" y "¿Como recaudar un pago con obra sociales?" | ✅ Respaldado |
| Conciliación de obras sociales | Artículo "Conciliaciones con obras sociales" (27/03/2026). Su video oficial muestra la pantalla "Conciliación Obras Sociales" del sistema, con filtros por sucursal y estado (pendiente o finalizado), monto solicitado y cobertura | ✅ Comprobado (video oficial) |
| Receta electrónica para Argentina, como complemento pago (+) | Artículo "Receta electrónica Argentina" (23/04/2026). Su video oficial muestra el formulario de receta con obra social y búsqueda de medicamentos. La condición de complemento pago se confirmó en la página de planes (https://www.softwaredentalink.com/ar/planes): "Recetas Electrónicas: +Adicional" en los tres planes | ✅ Comprobado (video oficial y página de planes) |

**Hallazgos:**

- Los artículos del centro de ayuda contienen solo un título y un video. Para pasar la función de "mencionada" a "comprobada" hubo que mirar el video.
- La condición de complemento pago de la receta electrónica no surge del centro de ayuda: hubo que cruzarla con la página de planes. Esa página también confirma que no hay precios publicados (se pide cotización) y que la API y la firma de documentos son adicionales.
- El pie de la página de planes identifica al proveedor: Engenis SpA (Santiago de Chile).

**Corrección aplicada:** ninguna. Las afirmaciones verificadas quedan respaldadas.


### Fuente 4. Odonto.ar, demo pública

- **URL:** https://odonto.ar/demo
- **Tipo de fuente:** demo pública interactiva del producto (recorrido guiado de 7 pasos, sin registrarse)
- **Fecha de consulta:** 01/12/2026

| Qué afirmaba el informe | Qué se encontró en la URL | Resultado |
|---|---|---|
| Link público de reserva | Paso 1: página pública `odonto.ar/turnos/consultorio-sur`, donde el paciente elige motivo, día y horario | ✅ Comprobado |
| Duración por motivo | Paso 1: cada motivo tiene su duración ("Control y limpieza" 30 min, "Me duele una muela" 30 min, "Arreglo / obturación" 60 min) | ✅ Comprobado |
| Agenda de día, semana y mes; agenda de equipo | Paso 2: vistas Día, Semana y Mes, dos profesionales, estados del turno y arrastrar y soltar | ✅ Comprobado |
| Odontograma interactivo con estados | Paso 3: estados Realizado, Planificado y A rehacer; marcas por cara, corona, extracción, conducto, implante y otras | ✅ Comprobado |
| Registro de autor y fecha en el odontograma | Paso 3: "Historial de cambios. Registro inmutable: quién cambió qué diente, cuándo" | ✅ Comprobado |
| Cálculo de la parte de la OS y del paciente | Pasos 4 y 5: arancel, monto que paga la obra social y copago, por plan y práctica | ✅ Comprobado |
| Panel de finanzas (declarado) | Paso 6: gráficos de facturación, cancelaciones y no-show, nuevos pacientes y cobros por obra social | ⬆️ Estaba como declarado; se comprueba en la demo |
| Recordatorios: No evidenciado | Paso 7: "Recordatorios semi automáticos por WhatsApp" | ❌ Error del informe: la demo los menciona |

**Hallazgos:**

- **Afirmación incorrecta:** el informe decía que Odonto.ar no evidencia recordatorios, pero la propia demo los menciona. Como solo aparecen en la lista de resumen (paso 7) y no se ven funcionando, corresponde clasificarlos como "declarados", no como "no evidenciados".
- **Clasificación por debajo de la evidencia:** el panel de finanzas figuraba como declarado, pero la demo lo muestra.
- Todas las demás afirmaciones se comprueban en la demo.

**Correcciones aplicadas:**

- Tabla A, fila 7, Automatización: "Recordatorios semi automáticos por WhatsApp (D, demo)".
- Tabla A, fila 7, Administración: los reportes de facturación, cancelaciones y cobros por obra social pasan a comprobados (demo).
- Fichas, Odonto.ar: se corrige "sin recordatorios evidenciados".


### Fuente 5. Odonto.ar, política de privacidad

- **URL:** https://odonto.ar/privacidad
- **Tipo de fuente:** documento legal del proveedor
- **Fecha de consulta:** 01/12/2026

| Qué afirmaba el informe | Qué se encontró en la URL | Resultado |
|---|---|---|
| Uso de Supabase con cifrado | Punto 5.1: servidores de Supabase "con cifrado en reposo y en tránsito" | ✅ Respaldado (como declaración) |
| Seguridad a nivel de fila (RLS) | Punto 5.2: "Políticas de seguridad a nivel de fila (RLS)" | ✅ Respaldado (como declaración) |
| Roles | Punto 5.2: control de acceso basado en roles y permisos | ✅ Respaldado (como declaración) |
| Cita la Ley 25.326 y a la AAIP | Sección 7 (derechos según la Ley 25.326) y sección 14 (AAIP como autoridad de control) | ✅ Comprobado |
| Política de septiembre de 2026 (Fichas) | "Última actualización: 19 de septiembre de 2026" | ✅ Comprobado |

**Hallazgos:**

- Todas las afirmaciones están en la URL.
- **Error de clasificación:** el informe marcaba toda la seguridad de Odonto.ar como "comprobada" por figurar en la política. Según el propio criterio del informe, una política de privacidad es una afirmación del proveedor: que la política cite la ley y a la AAIP es comprobable leyéndola, pero el uso de Supabase, el cifrado y RLS no se pueden comprobar desde afuera. Corresponde clasificarlos como "declarados".
- La política menciona un servicio de turnos online con página pública de reservas, en el que el paciente reserva, cancela y reprograma. Eso coincide con lo que el informe atribuye a la demo (fuente 4).

**Corrección aplicada** (tabla A, fila 7, columna de seguridad): "Supabase con cifrado; RLS; roles (D, política); cita la Ley 25.326 y a la AAIP (C, política)".

### Conclusión de la verificación

El discovery confirma un mercado fragmentado con huecos claros (agenda por sillón, lista de espera, ARCA y precios transparentes), pero lo que más me cambió la lectura fue verificar. Revisé 5 fuentes de 5 tipos distintos y la mayoría de las afirmaciones se confirmaron, aunque aparecieron errores reales: el precio de DentalSoft era escalonado y no por profesional (me di cuenta cuando moví el selector y el segundo profesional sumaba $10.000, no $60.000), el costo de WhatsApp lo cobra Meta, los recordatorios de Odonto.ar figuraban como no evidenciados aunque la demo los menciona, y la seguridad de Odonto.ar estaba como comprobada cuando era solo declarada. También vi que la página de DentalSoft cambió de un día al otro: el 01/12 los precios ya no estaban en la página de inicio. Aprendí que verificar lo que genera un agente no se resuelve al final: hay que volver a la fuente, mirar la fecha y separar comprobado de declarado.

---

## Referencias

Todas las fuentes se consultaron el 28/11/2026. Las marcadas con (V) se verificaron personalmente el 30/11 y 01/12/2026.

**Argentina**

- DentalSoft. Sitio oficial. https://dentalsoft.com.ar/ (V)
- DentalSoft. Demo del panel, sección "Suscripción". https://www.dentalsoft.com.ar/demo/panel (V, consultada el 01/12/2026)
- Dentalink. Sitio para Argentina. https://www.softwaredentalink.com/ar
- Dentalink. Planes. https://www.softwaredentalink.com/ar/planes (V)
- Dentalink. Centro de ayuda: módulo exclusivo para Argentina. https://ayuda.softwaredentalink.com/es/collections/19196578-modulo-exclusivo-para-argentina (V)
- AgendaPro. Sitio oficial. https://agendapro.com/
- AgendaPro. Software odontológico (Argentina). https://agendapro.com/ar/dental/software-odontologico
- AgendaPro. Planes (Argentina). https://agendapro.com/ar/planes
- ixi. Sitio oficial. https://ixi.ar/
- OCLÜ. Sitio oficial. https://www.oclucrm.com/
- DentalTec. Sitio oficial. https://web.dentaltec.com.ar/
- DentalTec. Preguntas frecuentes. https://web.dentaltec.com.ar/preguntas-frecuentes
- DentalTec. Funcionalidades. https://web.dentaltec.com.ar/funcionalidades
- Odonto.ar. Sitio oficial. https://odonto.ar/
- Odonto.ar. Demo pública. https://odonto.ar/demo (V)
- Odonto.ar. Política de privacidad. https://odonto.ar/privacidad (V)
- Turnito. App de turnos médicos (Argentina). https://turnito.app/ar/app-turnos-medicos/
- Turnito. Planes y precios. https://turnito.app/planes/ (V)
- Turnito. Blog del proveedor: "Las mejores apps de turnos para odontólogos en Argentina 2026". https://turnito.app/blog/las-mejores-apps-de-turnos-para-odontologos-en-argentina-2026/
- DENTQ. Sitio oficial. https://dosnubesmedia.com/dentiq
- OdontoGRAMA. Sitio oficial. https://odontograma.com.ar/
- OdontoApp. Sitio oficial. https://odontoapp.com.ar/
- OdontoApp. Política de privacidad. https://odontoapp.com.ar/privacidad

**Latinoamérica**

- Doctocliq. Sitio oficial. https://www.doctocliq.com/
- Doctocliq. Planes y precios. https://www.doctocliq.com/planes-y-precios
- Dentidesk. Sitio oficial. https://www.dentidesk.com/
- Dentidesk. Funcionalidades. https://www.dentidesk.com/dentidesk/feature
- Clinicorp. Sitio oficial. https://www.clinicorp.com/
- Clinicorp. Planes. https://www.clinicorp.com/planos

**Internacional**

- Clinic Cloud. Sitio oficial. https://clinic-cloud.com/
- Clinic Cloud. Tarifas. https://clinic-cloud.com/tarifas
- Dentally. Sitio oficial. https://dentally.com/
- Dentally. Precios. https://www.dentally.com/en-gb/pricing
- Dentally. Política de seguridad. https://www.dentally.com/en-gb/security-policy
- Curve Dental. Sitio oficial. https://www.curvedental.com/
- Curve Dental. Precios. https://www.curvedental.com/pricing
- Open Dental. Sitio oficial. https://www.opendental.com/
- Open Dental. Tarifas. https://www.opendental.com/site/fees.html
- Open Dental. Portal del paciente. https://www.opendental.com/site/patientportal.html

---

## Anexo 1. Sistemas identificados pero no evaluados

| Sistema | Motivo | Acción sugerida |
|---|---|---|
| Doctoralia Argentina / Docplanner | El servidor rechazó la conexión (ECONNREFUSED) | Revisión manual prioritaria |
| ZYRA (appzyra.ar) | El contenido se genera con JavaScript y no se pudo leer | Revisión manual en navegador; según buscadores, ofrece ARCA y WhatsApp |
| Reservo (reservo.cl) | El contenido se genera con JavaScript y no se pudo leer | Revisión manual; declara factura ARCA y MP para Argentina |
| MednIA, Benty, Dentiqa | Mencionados en una guía de Reservo que no se pudo leer; sin URL oficial confirmada | Confirmar existencia y URL |
| DrApp (drapp.la) | Lo menciona el blog de Turnito; no se leyó el sitio oficial | Revisión breve (generalista médico) |
| OdonticLabs (Córdoba) | Aparece en buscadores; no se leyó | Revisión breve |
| Gesden / Infomed (ES) | Conexión rechazada | Baja prioridad (mercado español) |

## Anexo 2. Precios de mensajería WhatsApp trasladados al consultorio

| Sistema | Modelo publicado |
|---|---|
| DentalSoft | USD 0,026 por recordatorio automático (plan Pro), cobrado por Meta |
| ixi | $45 + IVA por mensaje entregado, opcional |
| DentalTec | Paquetes: USD 9 (50 mensajes), USD 25 (150), USD 48 (300); periodicidad no indicada |
| Turnito | Cupo incluido: 30, 100 o 250 mensajes/mes según el plan (verificado el 30/11/2026) |
| AgendaPro, OCLÜ | Meta cobra los mensajes directamente al comercio |
| Doctocliq | Cupo incluido según el plan; el excedente "varía según el país" |
