# Matriz de cumplimiento de la rúbrica — alcance de Juan Felipe

La rúbrica oficial es `docs/rubrica/proyecto-Eval3.pdf`. Esta matriz ubica las
evidencias relevantes, pero no asigna puntajes ni reemplaza la evaluación del
profesor. Los estados “parcial” reflejan dependencias observables; “externo” no
atribuye a Juan Felipe el trabajo de otro integrante.

| Criterio de rúbrica | Peso | Responsable principal | Evidencia relacionada con este alcance | Estado verificable |
|---|---:|---|---|---|
| Persistencia políglota | 10% | Equipo; informes: Juan Felipe | Agregación Mongo, resolución Oracle por `subscriptionId`, integración real Atlas+Oracle y benchmark Mongo local | Parcial: integra de punta a punta, pero 2 sesiones no resuelven a suscripción Oracle |
| Modelo documental | 10% | Johan David Mora Guzmán | Catálogo documental y evidencias generales del módulo Mongo en `docs/modelos/catalogo-mongodb.md` | Externo a Juan Felipe; evidencia del módulo debe ser sustentada por Johan |
| Implementación y datos relacionales | 5% | Santiago Florez Solarte; modelo/catálogo: Juan Felipe | Modelo implementado y snapshot del diccionario `catalogo-esquema-20261129.md` | Parcial: faltan en el Oracle consultado varios checks e índices del DDL; el dueño debe confirmar el despliegue |
| Implementación MongoDB | 15% | Johan David Mora Guzmán | Catálogo, scripts, validadores y pruebas Mongo del proyecto; benchmark de sesiones incluido en este alcance | Externo para el módulo; el benchmark de informes sí fue medido localmente, no valida todo el módulo de Johan |
| Aplicación e integración | 10% | Equipo; informes: Juan Felipe | Informes Thymeleaf, CSV, visualizaciones y consultas reales de ingresos/consumo | Parcial: informes verificados; referencias históricas por reconciliar |
| Transacciones y concurrencia | 10% | Santiago Florez Solarte y responsables de Playback | Evidencias de facturación y actividad bajo `docs/pruebas/` | No evaluado por este cierre; no atribuir resultado sin revisar la evidencia y ejecución propia del responsable |
| Optimización de consultas e índices | 5% | Juan Felipe para consultas de informes | Benchmark Oracle 200k y Mongo 500k, índices candidatos, planes, mediciones y equivalencia | Verificado en motores locales aislados; Oracle solo dispone de planes estimados por limitación V$ |
| Seguridad | 5% | Juan José Aponza; autorización de informes: Juan Felipe | Rutas administrativas y tests MVC de acceso anónimo, no-admin y admin | Verificado para endpoints mediante tests MVC; falta una prueba E2E de login en navegador |
| Sustentación individual | 30% | Cada integrante | `informe-final.md`, `decisiones-tecnicas.md`, matrices y evidencias reproducibles | Preparación documentada; la sustentación oral aún no se ha evaluado |

Los pesos suman 100%. La matriz de requisitos funcionales y las limitaciones
técnicas están en `matriz-trazabilidad.md` y `matriz-no-funcionales.md`.
