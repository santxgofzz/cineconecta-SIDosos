# Evidencias de integración React + bases compartidas (Juan José Aponza)

Fecha de verificación: **29 de noviembre de 2026**  
Rama base: `develop` (`e3a3b70`) + fix de zona horaria UTC en `JdbcAccountDataGateway` y `requireSubscription` en `/profiles` (`frontend/src/App.jsx`).  
Entorno real: **Oracle ICESI (`ESTUD`, esquema compartido)** + **MongoDB Atlas (`cineconecta`)**, perfil Spring Boot `shared` (`ddl-auto: validate`), cliente React + Vite (`frontend/`).

---

## 1. Hallazgo crítico detectado y corregido durante la validación real

- **Bug encontrado:** al registrar una cuenta nueva y contratar un plan en vivo desde Colombia (UTC-5), `JdbcBillingRepository` guardaba `SUBSCRIPTIONS.startsAt` en **UTC**, mientras `JdbcAccountDataGateway.findActiveSubscriptionId` enviaba `Timestamp.from(at)` en hora local de la JVM (UTC-5). Esto hacía que `CatalogService` y `PlaybackService` devolvieran `HTTP 403` (*"Necesitas una suscripción vigente"*) durante las primeras 5 horas tras cualquier compra nueva.
- **Corrección aplicada:**
  - `src/main/java/co/edu/icesi/cineconecta/integration/JdbcAccountDataGateway.java`: conversión explícita a reloj UTC (`asUtcTimestamp(at)`), alineada con `JdbcBillingRepository` y `hibernate.jdbc.time_zone: UTC`.
  - `src/test/java/co/edu/icesi/cineconecta/integration/JdbcAccountDataGatewayTest.java`: prueba unitaria `convertsInstantToUtcWallClockTimestampForOracle`.
  - `frontend/src/App.jsx`: agregado `requireSubscription` a `/profiles` para redirigir automáticamente a `/plans` cuando no existe suscripción vigente (manteniendo `/profiles/manage` accesible para desactivar perfiles excedentes antes de bajar de plan).

---

## 2. Evidencia del flujo completo E2E (Registro -> Contratación -> Perfiles -> Catálogo -> Mi lista -> Reproducción -> Persistencia)

Cuenta nueva registrada en vivo sobre Oracle `ESTUD`:
- **Correo:** `qa.aponza.20261129@ejemplo.invalid` (`accountId: 100`, `QA Aponza E2E`)
- **Suscripción:** `#100005` (`Plan Familiar`, `$49.900`, `maxProfiles: 3`, `startsAt: 2026-11-30T00:13:05.032Z`, `endsAt: 2026-12-30T00:13:05.032Z`)
- **Perfiles creados:** `Adulto` (`profileId: 100`, `18+`) e `Infantil` (`profileId: 101`, `7+`)

| Caso verificado | Resultado observado |
|---|---|
| Registro de cuenta nueva en `/register` | `POST /api/auth/register` -> `HTTP 201`, redirección a `/login?registered=1`. |
| Login sin suscripción vigente | Redirección automática a `/plans` (*"Aún no tienes una suscripción vigente"*). |
| Pago simulado rechazado | `HTTP 400` (*"El pago simulado fue rechazado"*), sin registrar pago ni suscripción (`Historial (0)`). |
| Pago simulado aprobado (`Plan Familiar`) | `HTTP 201` (`subscriptionId: 100005`), habilita creación de perfiles (`0 / 3`). |
| Reinicio del backend (`:8080`) | Cuenta `100`, suscripción `#100005` y perfiles `100`/`101` intactos en Oracle `ESTUD`. |
| Catálogo perfil `Infantil` (`7+`) | `13` títulos visibles (`0+` y `7+`); `0` títulos `12+`/`15+`/`18+`. |
| Acceso directo a título restringido (`CNT-001`, `12+`) desde `Infantil` (`7+`) | Detalle: `HTTP 404 CONTENT_NOT_FOUND` (*"El contenido no está disponible en este perfil"*). Reproducción: `HTTP 403 AGE_RATING_EXCEEDED`. |
| Catálogo perfil `Adulto` (`18+`) | `53` títulos disponibles desde MongoDB Atlas. |
| **Mi lista** (`/mi-lista`) | `La ruta del viento` (`CNT-001`, `12+`, `Disponible`) mostrada y sincronizada entre sesiones. |
| Reproductor simulado y guardado periódico (`5 s`) | Reanudó desde `0:02`; latido automático `WATCH` (+5 s) guardó `HTTP 200` (`positionSeconds: 7`, `watchedSeconds: 5`); `Pausar y guardar sesión` cerró sesión `2fcf18e4-f47b-4857-bdce-6508c1833eed` como `paused` en `0:07`. |
| **Continuar viendo** e **Historial** (`/profiles/100/activity`) | `Continuar viendo (1)` (`La ruta del viento`, `0:07 / 97:00`), `Mi lista (1)` e `Historial de sesiones (4)` desde MongoDB Atlas. |
| Cierre de sesión y re-login | `POST /logout` -> `/login?logout=1`; al volver a iniciar sesión entra directo a `/profiles` **sin exigir nuevo pago**, conservando Mi lista y progreso. |

---

## 3. Evidencia de concurrencia, sincronización multi-sesión y aislamiento

Ejecutado contra el backend vivo (`:8080`) conectado a Oracle `ESTUD` y MongoDB Atlas con dos sesiones independientes (Sesión A y Sesión B) y una cuenta tercera (`individual@ejemplo.invalid`):

| Caso verificado | Resultado observado |
|---|---|
| Acceso a perfiles ajenos (`individual@ejemplo.invalid` -> perfil `100`) | `HTTP 403 PROFILE_NOT_ALLOWED` en `/catalog`, `/my-list` y `/playback/sessions`. |
| Creación simultánea de perfiles en el último cupo (`2 / 3` activos, 2 hilos concurrentes `POST /api/profiles`) | 1 petición `HTTP 201` (`profileId: 102`) y 1 petición `HTTP 409 PROFILE_LIMIT_EXCEEDED`; total activos = `3 / 3` (no se superó el límite). |
| Cambio de clasificación desde Sesión B (`18+` -> `7+`) | Sesión A recibió inmediatamente `HTTP 403 AGE_RATING_EXCEEDED` al intentar reproducir `CNT-001` (`12+`). |
| Desactivación de perfil seleccionado desde Sesión B | Sesión A recibió inmediatamente `HTTP 403 PROFILE_INACTIVE` en `/catalog` y `/playback/sessions`. |
| Reproducción simultánea en 2 pestañas (`Adulto`, `CNT-001`) | Pestaña 1 (`eade5864-...`) y Pestaña 2 (`97e6d9b3-...`) abrieron sesión; al enviar `WATCH`, Pestaña 1 recibió `HTTP 409` (sesión reemplazada, no sobrescribe progreso reciente) y Pestaña 2 guardó `HTTP 200` (`positionSeconds: 2`). |
| Sincronización de Mi lista entre sesiones | Sesión A agregó `CNT-001` (`HTTP 201`) y Sesión B la consultó de inmediato (`1` elemento). |

---

## 4. Pruebas automatizadas integradas

- **Frontend (`Set-Location frontend; npm.cmd run build`):** `vite build` exitoso (`2196 modules transformed`, `dist/assets/index-CZYckxuW.js 375.70 kB`, `0` errores).
- **Backend (`mvn -B test`):** `BUILD SUCCESS` en `16.300 s` (`Tests run: 230, Failures: 0, Errors: 0, Skipped: 15`; `215` pruebas unitarias/MVC/seguridad aprobadas incluyendo `JdbcAccountDataGatewayTest` `13/13`, y `15` pruebas de integración condicionadas por variables de entorno omitidas).

---

## 5. Pendientes físicos de equipo (fuera de una sola máquina)

1. **Prueba física en dos computadores distintos** (Computador A y Computador B conectados simultáneamente a `ESTUD` y Atlas, dentro y fuera de la universidad) siguiendo `docs/despliegue-compartido.md`.
2. **Re-verificación tras cambios de Fajardo y Pipe** (reconciliación de duración / regla del 90% y gráficas de reportes).
