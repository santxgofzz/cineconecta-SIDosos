# Guía de despliegue compartido (Oracle remoto + MongoDB Atlas + React)

Esta guía describe cómo ejecutar **CineConecta** desde cualquier computador del equipo conectándose a las mismas bases de datos compartidas (Oracle `ESTUD` y MongoDB Atlas) sin perder ni sobrescribir datos existentes.

## 1. Requisitos previos

- **Java 21** y **Maven 3.9+**
- **Node.js 20+** (`npm` / `npm.cmd`)
- Acceso de red a:
  - **Oracle ICESI (`ESTUD`)**: `200.3.193.24:1522/ESTUD` (desde fuera de la universidad requiere VPN institucional si el puerto no responde directamente).
  - **MongoDB Atlas**: clúster compartido del equipo con IP autorizada en *Network Access*.

## 2. Variables de entorno (`.env` local, nunca en Git)

Copiar `.env.example` a `.env` en la raíz del proyecto y completar únicamente las credenciales reales acordadas por el equipo:

```env
SPRING_PROFILES_ACTIVE=shared
SERVER_PORT=8080

# Oracle remoto compartido (mismo esquema para los 5 integrantes)
# Cada integrante usa su propio usuario Oracle con permisos mínimos y apunta al esquema dueño en ORACLE_SCHEMA
ORACLE_JDBC_URL=jdbc:oracle:thin:@//200.3.193.24:1522/ESTUD
ORACLE_USERNAME=TU_USUARIO_ORACLE
ORACLE_PASSWORD=TU_CLAVE_ORACLE
ORACLE_SCHEMA=ESQUEMA_DUENO_ORACLE

# MongoDB Atlas compartido (base de demostración)
MONGO_URI=mongodb+srv://USUARIO:CLAVE@CLUSTER.mongodb.net/cineconecta?retryWrites=true&w=majority&appName=CineConecta

# Orígenes permitidos para la interfaz React (CORS con cookies)
CORS_ALLOWED_ORIGINS=http://localhost:5173,http://127.0.0.1:5173
```

> **Importante:**
> - El archivo `.env` está ignorado por `.gitignore`. **Nunca** hagas commit de contraseñas ni de cadenas `mongodb+srv://` con credenciales reales.
> - El perfil `shared` usa `spring.jpa.hibernate.ddl-auto=validate`, por lo que el arranque del backend **nunca elimina ni sobrescribe** tablas ni documentos existentes.

## 3. Separación de bases de datos

| Perfil Spring | Uso | Oracle | MongoDB |
| --- | --- | --- | --- |
| `shared` | Demostración y desarrollo colaborativo (por defecto recomendado) | Esquema compartido en `ESTUD` (`ORACLE_SCHEMA`) | Base `cineconecta` en MongoDB Atlas |
| `dev` | Desarrollo local aislado | `ORACLE_JDBC_URL` | `MONGO_URI` (Atlas o instancia local explícita) |
| `test` | Pruebas automatizadas y benchmarks | Variables `CINECONECTA_ORACLE_TEST_*` o esquema dedicado | Base separada (`cineconecta_test` / `MONGO_TEST_URI`), con `auto-index-creation: false` |

## 4. Arranque del backend y la interfaz React

### Opción A: PowerShell (Windows)

```powershell
# Cargar variables de .env en la sesión actual
Get-Content .env | ForEach-Object {
  if ($_ -match '^\s*([^#][^=]+)=(.*)$') {
    [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process')
  }
}

# Terminal 1: Backend Spring Boot (puerto 8080)
mvn spring-boot:run

# Terminal 2: Interfaz React (puerto 5173)
cd frontend
npm.cmd install
npm.cmd run dev
```

### Opción B: Bash (Linux / macOS)

```bash
set -a && source .env && set +a

# Terminal 1: Backend Spring Boot
mvn spring-boot:run

# Terminal 2: Interfaz React
cd frontend && npm install && npm run dev
```

## 5. URLs de acceso

- **Interfaz cliente (React):** `http://localhost:5173`
  - Registro y login: `/register`, `/login`
  - Planes, pago simulado e historial: `/plans`
  - Selección y administración de perfiles: `/profiles`, `/profiles/manage`
  - Catálogo y detalle: `/profiles/:profileId/catalog`, `/profiles/:profileId/catalog/:contentId`
  - Mi lista (pestaña independiente): `/mi-lista`
  - Continuar viendo e historial: `/profiles/:profileId/activity`
  - Reproductor simulado: `/profiles/:profileId/player?contentId=...`
- **Portal administrativo (Thymeleaf + MongoDB):** `http://localhost:8080/admin/login` (`/admin/contents`, `/admin/reportes`)

> El aislamiento entre clientes y administradores está garantizado por cadenas de seguridad independientes (`AdminSecurityConfig` y `SecurityConfig`): una sesión de cliente no puede acceder a `/admin/**` ni `/api/admin/**`, y una sesión de administrador no puede acceder a `/api/accounts/**` ni `/api/profiles/**`.

## 6. Endpoints consumidos por React y flujo de autenticación

1. **Autenticación y CSRF:** React solicita `GET /api/auth/csrf` y envía `X-CSRF-TOKEN` con `credentials: 'include'` (`HttpOnly` + `SameSite=Lax`, CORS habilitado para `CORS_ALLOWED_ORIGINS`).
   - Registro en Oracle: `POST /api/auth/register`
   - Login/Logout por sesión: `POST /login`, `POST /logout`
   - Estado de cuenta: `GET /api/accounts/me`
2. **Planes y contratación (Oracle):**
   - `GET /api/subscriptions/plans`, `GET /api/subscriptions/history`, `POST /api/subscriptions/purchase`
3. **Perfiles (Oracle):**
   - `GET/POST /api/profiles`, `GET/PUT /api/profiles/{profileId}`, `POST /api/profiles/{profileId}/deactivate`, `POST /api/profiles/{profileId}/reactivate`
4. **Catálogo, Mi lista, actividad y reproducción (MongoDB + validación Oracle):**
   - `GET /api/profiles/{profileId}/catalog`, `GET /api/profiles/{profileId}/catalog/{contentId}`
   - `GET /api/profiles/{profileId}/my-list`, `PUT/DELETE /api/profiles/{profileId}/my-list/{contentId}`
   - `GET /api/profiles/{profileId}/continue-watching`, `GET /api/profiles/{profileId}/history`
   - `POST /api/profiles/{profileId}/playback/sessions`, `POST /api/profiles/{profileId}/playback/sessions/{sessionId}/events` (`WATCH` periódico cada 5 s, `SEEK`, `PAUSE`, `FINISH`)

## 7. Verificación con dos computadores independientes

1. En el **Computador A**:
   - Registrar una cuenta nueva en `http://localhost:5173/register`.
   - Iniciar sesión, contratar un plan en `/plans` (pago aprobado) y crear un perfil (ej. `Infantil`, clasificación `7+`).
   - Iniciar reproducción de una película y esperar el guardado automático cada 5 s o pausar con **Pausar y guardar sesión**.
2. En el **Computador B** (con su propia instancia del backend apuntando al mismo Oracle y MongoDB Atlas):
   - Iniciar sesión en `/login` con la cuenta creada en el Computador A.
   - Confirmar que entra directo a `/profiles` (suscripción vigente leída desde Oracle) y que aparece el perfil `Infantil`.
   - Entrar al catálogo y confirmar que aparece el progreso guardado en **Continuar viendo** (leído desde MongoDB Atlas).
   - Cambiar la clasificación del perfil desde el Computador A y volver al Computador B: al enfocar la pestaña o navegar, se refleja la clasificación actualizada y el backend valida siempre la versión vigente en Oracle.
