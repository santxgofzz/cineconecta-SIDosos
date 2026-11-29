# Módulo watchlist — Mi lista (RF-15)

| Método | Ruta | Resultado |
|---|---|---|
| GET    | `/profiles/{profileId}/my-list` | Página HTML de Mi lista autorizada en el servidor |
| GET    | `/api/profiles/{profileId}/my-list` | Lista del perfil con metadatos de portada y `availability` (`AVAILABLE`, `RETIRED`, `UNAVAILABLE`) |
| GET    | `/api/profiles/{profileId}/my-list/{contentId}` | Estado de un título puntual (`inList`, `item`) para sincronizar botones entre pestañas/dispositivos |
| POST   | `/api/profiles/{profileId}/my-list` (`{contentId}`) | 201 si se agregó, 200 si ya estaba (idempotente) |
| PUT    | `/api/profiles/{profileId}/my-list/{contentId}` | 201 si se agregó, 200 si ya estaba (idempotente) |
| DELETE | `/api/profiles/{profileId}/my-list/{contentId}` | 204 (idempotente; funciona también con títulos retirados) |

- **Persistencia en MongoDB / Atlas**: colección `my_list` con escritura confirmada por mayoría (`w=majority` en `mongodb+srv`), reintentos ante fallos transitorios y resolución automática de la base `cineconecta` si la URI de Atlas no especifica nombre de BD.
- **Sin duplicados**: normalización de `contentId`, consulta previa e índice único compuesto `uq_my_list_profile_content` sobre `(profileId, contentId)` para cubrir solicitudes concurrentes.
- **Independencia por perfil y sincronización**: cada operación filtra por `profileId`, sin estado en sesión HTTP (`Cache-Control: no-store`), de modo que cualquier dispositivo conectado a la cuenta ve los mismos cambios de inmediato.
- **Contenidos retirados**: solo se agregan contenidos publicados dentro de la edad máxima del perfil; si un título se retira después, su referencia se conserva en `my_list` marcada como `RETIRED` y puede quitarse cuando el usuario lo decida.
- **Autorización por operación**: cuenta tomada siempre de la sesión (`CurrentAccount`) y verificación en Oracle de perfil propio y activo (`ProfileGuard`) antes de leer o escribir en MongoDB.
