# FoodxEver

FoodxEver es una plataforma web para conectar establecimientos de alimentos con consumidores interesados en adquirir productos disponibles a precios reducidos. La aplicación es una plataforma MVC renderizada en servidor con **Spring Boot + Thymeleaf + Bootstrap + PostgreSQL**.

## Tecnologías

- Java 25 y Spring Boot 4.1.1.
- Spring MVC, Thymeleaf y Bootstrap 5.
- Spring Data JPA / Hibernate y PostgreSQL.
- Spring Security con autenticación por correo y contraseña.
- BCrypt para almacenar contraseñas.
- Spring Mail para notificaciones por correo.
- REST API propia para consultas y reservas.
- API externa endpoint.pe para consultar el tipo de cambio publicado por SUNAT.
- Cliente HTTP externo para demostrar la API; la colección Postman incluida es opcional.

## Funcionalidades principales

- Catálogo y mantenimiento de productos, establecimientos y categorías.
- Registro e inicio de sesión de consumidores.
- Administración de usuarios y asignación de roles.
- Al crear un establecimiento, el sistema crea y vincula una cuenta `ESTABLECIMIENTO` usando el correo registrado en el formulario.
- Activación de cuentas de establecimiento mediante un enlace de un solo uso enviado por correo, válido durante 24 horas; el responsable establece su propia contraseña.
- Reservas, consulta de reservas y seguimiento de estados.
- Descuento transaccional de inventario al reservar y devolución al cancelar una reserva pendiente.
- Historial automático de cambios de las reservas.
- Gestión de pagos como registros administrativos; no se conecta a una pasarela bancaria.
- Reseñas asociadas a una reserva completada del consumidor.
- Horarios de recojo, consultas con DTO y estadísticas.
- Notificación por correo al consumidor y al administrador cuando se registra una reserva.
- Consulta y conversión referencial USD/PEN con datos recientes de tipo de cambio SUNAT.
- Portada con productos destacados y métricas obtenidas de la base de datos.
- Catálogo filtrado según el rol: público/consumidor, establecimiento propietario y administración.
- Panel propio para cada establecimiento y panel administrativo con actividad reciente.

## Roles y permisos

| Rol | Permisos principales |
|---|---|
| `ADMIN` | Gestión administrativa, usuarios y roles, categorías, establecimientos, productos, reservas, pagos, horarios, reseñas, consultas y estadísticas. |
| `ESTABLECIMIENTO` | Mantener los productos de su establecimiento asignado, consultar sus reservas y marcar como completadas las reservas de su local. |
| `CONSUMIDOR` | Consultar el catálogo, reservar productos, consultar y cancelar sus propias reservas pendientes y reseñar reservas completadas de su cuenta. |

El registro público (`/registro`) crea únicamente consumidores. Los establecimientos solo los crea un administrador. Al registrar uno, FoodxEver prepara automáticamente una cuenta `ESTABLECIMIENTO` con el correo del negocio, la vincula al local y envía al responsable un enlace para establecer su contraseña. La cuenta permanece deshabilitada hasta completar la activación. Para establecimientos creados antes de esta mejora, el administrador puede usar **Crear cuenta y enviar activación** desde la lista de establecimientos. La administración manual de usuarios sigue disponible en `/administracion/usuarios`.

## Base de datos

El modelo utiliza 11 tablas: `roles`, `usuarios`, `establecimientos`, `categorias`, `productos`, `reservas`, `metodos_pago`, `pagos`, `resenas`, `historial_reservas` y `horarios_recojo`.

Hibernate utiliza `spring.jpa.hibernate.ddl-auto=update` para crear las tablas faltantes y añadir las nuevas columnas. La tabla `usuarios` incorpora `habilitado`, `token_activacion_hash` y `token_activacion_expira` para controlar la activación de responsables. En cuentas existentes, `habilitado` conserva el valor predeterminado `true`. Antes de usar esta versión con una base existente, realiza una copia de seguridad.

La entidad `reservas` añade `inventario_descontado`. En registros antiguos, la nueva columna queda en `false`: esas reservas se crearon antes del control de inventario y no se debe devolver stock al cancelarlas. Las reservas nuevas descuentan stock y quedan marcadas; al cancelar una reserva pendiente, el sistema devuelve las unidades una sola vez.

## Requisitos

- JDK 25.
- PostgreSQL y una base de datos llamada `foodxever`.
- Windows: PowerShell y el wrapper Maven incluido (`mvnw.cmd`).

## Ejecución local en Windows

1. Descomprime el proyecto y abre la carpeta que contiene `pom.xml` y `mvnw.cmd` en VS Code.
2. Crea la base de datos `foodxever` en PostgreSQL si todavía no existe.
3. Copia el ejemplo de configuración local:

```powershell
Copy-Item src/main/resources/application-local.example.properties src/main/resources/application-local.properties
```

4. Abre `src/main/resources/application-local.properties` y reemplaza `CAMBIA_ESTE_VALOR` por la contraseña de tu PostgreSQL. Este archivo no debe subirse a GitHub.
5. Si todavía no existe un usuario administrador en la base, configura las variables para crearlo al iniciar:

```powershell
$env:FOODXEVER_ADMIN_EMAIL="admin@foodxever.com"
$env:FOODXEVER_ADMIN_PASSWORD="UsaUnaClaveFuerteDeAlMenos10"
```

El inicializador crea ese administrador solo si el correo aún no existe. Si ya tienes un administrador, no necesitas crear otro.
6. Activa el perfil local y arranca el proyecto:

```powershell
$env:SPRING_PROFILES_ACTIVE="local"
.\mvnw.cmd spring-boot:run
```

Abre `http://localhost:8080`.

Los consumidores se registran desde la página **Registrarse**. Para crear un establecimiento, entra como ADMIN en **Establecimientos → Nuevo establecimiento**, completa sus datos y el correo del responsable. Para activar negocios existentes sin propietario, utiliza **Crear cuenta y enviar activación** desde la lista. Los enlaces de activación se envían mediante la API HTTPS de Resend cuando `MAIL_ENABLED=true` y la clave de Resend está configurada.

### Variables de entorno opcionales

| Variable | Uso |
|---|---|
| `SPRING_DATASOURCE_URL` | URL JDBC de PostgreSQL; en Railway se configura en el servicio. |
| `SPRING_DATASOURCE_USERNAME` | Usuario de PostgreSQL. |
| `SPRING_DATASOURCE_PASSWORD` | Contraseña de PostgreSQL. |
| `FOODXEVER_ADMIN_EMAIL` | Correo del administrador inicial, si hace falta crearlo. |
| `FOODXEVER_ADMIN_PASSWORD` | Contraseña del administrador inicial; mínimo 10 caracteres. |
| `FOODXEVER_DEMO_EMAIL` | Opcional: correo para una cuenta consumidora de demostración. |
| `FOODXEVER_DEMO_PASSWORD` | Opcional: contraseña de demostración; entre 8 y 72 caracteres. |
| `MAIL_ENABLED` | `true` para habilitar notificaciones por correo; por defecto `false`. |
| `RESEND_API_KEY` | Clave API de Resend (`re_...`); solo se usa en el servidor. |
| `RESEND_FROM` | Remitente. Sin dominio verificado, usa `FoodxEver <onboarding@resend.dev>`. |
| `RESEND_TEST_MODE` | `true` redirige los mensajes al buzón propietario de Resend; `false` solo después de verificar un dominio propio. |
| `RESEND_TEST_RECIPIENT` | Dirección de correo con la que se creó la cuenta Resend; es el único destino permitido para el remitente de prueba. |
| `FOODXEVER_NOTIFICATIONS_EMAIL` | Dirección administrativa prevista para las alertas; en modo de prueba se redirige al buzón de pruebas. |
| `FOODXEVER_BASE_URL` | URL pública de FoodxEver para construir enlaces de activación; local usa `http://localhost:8080`. |
| `FOODXEVER_API_TOKEN` | Token Bearer de endpoint.pe para el tipo de cambio SUNAT. |
| `FOODXEVER_TIPO_CAMBIO_URL` | URL de la API externa; tiene un valor por defecto. |

No escribas contraseñas, contraseñas de aplicación ni tokens dentro del código, documentos o capturas. Usa variables de entorno y conserva `application-local.properties` fuera de Git.

## Seguridad con Spring Security

- El inicio de sesión lo procesa Spring Security usando el correo y la contraseña del formulario `/login`.
- `FoodxEverUserDetailsService` carga la cuenta desde PostgreSQL y verifica el hash BCrypt.
- Los roles se convierten en autoridades `ROLE_ADMIN`, `ROLE_ESTABLECIMIENTO` y `ROLE_CONSUMIDOR`.
- Las rutas de administración están restringidas a `ADMIN`.
- Las operaciones de establecimiento verifican tanto el rol como el propietario real del local.
- Los consumidores solo consultan y gestionan sus reservas.
- Los formularios web conservan la protección CSRF predeterminada de Spring Security.
- La API REST usa HTTP Basic sin sesión y se consume desde clientes externos como Postman. Sus operaciones de escritura aceptan únicamente el rol correspondiente.

La navegación oculta acciones que el rol no puede usar, pero la autorización real se verifica también en Spring Security y en los controladores/servicios.

## Notificaciones por correo (Resend)

FoodxEver utiliza la API HTTPS de Resend para enviar correo transaccional; no utiliza SMTP ni requiere `spring-boot-starter-mail`. `CuentaEstablecimientoMailService` envía enlaces de activación de un solo uso, válidos durante 24 horas. `ReservaMailService` envía una confirmación al consumidor y un aviso al correo administrativo cuando se registra una reserva. Un fallo de correo no revierte una reserva ni altera el inventario.

### Modo de prueba sin dominio propio

Resend permite probar la integración con `onboarding@resend.dev`, pero restringe los mensajes de prueba al correo propietario de la cuenta Resend. Por eso FoodxEver incluye `RESEND_TEST_MODE=true`: todos los mensajes se redirigen a `RESEND_TEST_RECIPIENT`; el asunto y el cuerpo identifican el destinatario real previsto. Esto permite probar los contenidos y enlaces, pero **no significa que el consumidor, el responsable del establecimiento o el administrador reciban el correo en sus propias direcciones**.

Para utilizar este modo, crea una cuenta en [Resend](https://resend.com/signup), genera una API key con permiso de envío (*Sending access*) en **API Keys** y configura antes de iniciar Spring:

```powershell
$env:MAIL_ENABLED="true"
$env:RESEND_API_KEY="re_TU_CLAVE"
$env:RESEND_FROM="FoodxEver <onboarding@resend.dev>"
$env:RESEND_TEST_MODE="true"
$env:RESEND_TEST_RECIPIENT="correo_de_tu_cuenta_resend@example.com"
$env:FOODXEVER_NOTIFICATIONS_EMAIL="correo-administrativo-previsto@example.com"
$env:FOODXEVER_BASE_URL="http://localhost:8080"
```

En Railway, registra las mismas variables en el servicio de FoodxEver; usa la URL pública HTTPS real en `FOODXEVER_BASE_URL`. No compartas ni subas `RESEND_API_KEY` a GitHub.

### Envíos reales a consumidores y establecimientos

Para entregar mensajes a destinatarios arbitrarios, Resend exige añadir y verificar un dominio propio en el panel de [Domains](https://resend.com/docs/dashboard/domains/introduction) y publicar los registros DNS que proporciona. La documentación de [errores de Resend](https://resend.com/docs/api-reference/errors) describe el HTTP 403 que se devuelve al intentar usar el remitente de pruebas con otros destinatarios. Cuando aparezca verificado, cambia `RESEND_FROM` por una dirección de ese dominio (por ejemplo, `FoodxEver <notificaciones@correo.tudominio.com>`) y establece `RESEND_TEST_MODE=false`. No uses una dirección `@gmail.com` como remitente de Resend ni desactives el modo de prueba antes de verificar el dominio.

Si Resend rechaza un mensaje, revisa los logs del servicio: el código registra el estado HTTP y la respuesta de error del proveedor. La creación de cuentas y reservas se conserva; los mensajes fallidos pueden reenviarse desde la opción de activación del establecimiento.

## API REST propia

La API de FoodxEver se sirve desde el mismo backend y está diseñada para consumirse desde un cliente HTTP externo. La colección Postman incluida es solo una herramienta de prueba opcional; la aplicación principal funciona sin Postman.

| Método | Endpoint | Acceso | Descripción |
|---|---|---|---|
| `GET` | `/api/productos` | Público | Lista productos activos con stock. |
| `GET` | `/api/productos/{id}` | Público | Consulta un producto disponible. |
| `GET` | `/api/establecimientos` | Público | Lista establecimientos activos. |
| `POST` | `/api/reservas` | Basic Auth: `CONSUMIDOR` | Registra una reserva, valida stock, calcula el total y descuenta inventario. |
| `GET` | `/api/reservas/mias` | Basic Auth: `CONSUMIDOR` o `ADMIN` | Lista las reservas propias de la cuenta autenticada. |
| `GET` | `/api/reservas/{id}` | Basic Auth: propietario o `ADMIN` | Consulta una reserva individual sin revelar reservas ajenas. |
| `GET` | `/api/tipo-cambio` | Público | Devuelve el dato SUNAT consultado por el backend. |

Para `POST /api/reservas`, envía JSON, por ejemplo:

```json
{
  "productoId": 1,
  "cantidad": 2
}
```

Usa Basic Auth con el correo y la contraseña de un consumidor. La API devuelve HTTP `201` si crea la reserva, `409` si no hay stock o el producto no está disponible y `401/403` ante problemas de autenticación o permisos.

### Colección Postman opcional

Si se desea utilizar Postman para pruebas técnicas, importa estos archivos desde la carpeta `Postman`:

- `FoodxEver.postman_collection.json` — colección de solicitudes.
- `FoodxEver_Local.postman_environment.json` — entorno local de ejemplo.

Completa las variables `consumidorCorreo`, `consumidorPassword`, `productoId` y `cantidad`. Ejecuta primero las consultas públicas y después las solicitudes protegidas. La colección guarda el ID de la última reserva creada para consultar su detalle.

## API externa: tipo de cambio SUNAT

La página `/tipo-cambio` y el endpoint `/api/tipo-cambio` consumen `GET https://api.endpoint.pe/v1/tipo-cambio` desde el backend. La autenticación del proveedor se realiza con `Authorization: Bearer <token>`; el token se almacena en `FOODXEVER_API_TOKEN` (o en `foodxever.api.tipo-cambio.token` dentro de una configuración local privada) y nunca se entrega al navegador. La respuesta se conserva en caché durante 24 horas, porque SUNAT publica el valor por día y cada consulta exitosa consume un crédito.

La página `/tipo-cambio` tiene un conversor en ambos sentidos: USD → PEN usa el tipo de compra, y PEN → USD usa el tipo de venta. En el catálogo y en el detalle de producto, el usuario puede solicitar el equivalente aproximado en USD. El precio real, las reservas y los pagos de FoodxEver permanecen en PEN; el equivalente es solo informativo y no modifica datos guardados.

El servicio devuelve fecha, moneda, compra, venta y fuente SUNAT. El resultado se conserva en caché durante 24 horas para reducir consultas. USD → PEN utiliza el tipo de compra; PEN → USD utiliza el tipo de venta. En los precios del catálogo el equivalente USD es informativo y utiliza el tipo de venta. Ningún precio, reserva ni pago se modifica por esta conversión.

Para habilitarlo:

1. Crea una cuenta en [endpoint.pe](https://endpoint.pe/) y verifica el correo.
2. Genera una API key desde el panel de la cuenta.
3. Configura `FOODXEVER_API_TOKEN` en el entorno donde se ejecuta Spring Boot. En PowerShell local, antes de iniciar la aplicación, ejecuta `$env:FOODXEVER_API_TOKEN="ep_live_TU_CLAVE"`. También puedes guardarlo como `foodxever.api.tipo-cambio.token=TU_CLAVE` dentro de `application-local.properties`, que debe permanecer fuera de Git.
4. Abre `/tipo-cambio` o consulta `GET /api/tipo-cambio`.

La documentación del proveedor indica 150 consultas gratuitas al mes por cuenta nueva y autenticación Bearer. La API de tipo de cambio consume un crédito por resultado. Consulta las condiciones vigentes del proveedor antes de usarla fuera de la demostración académica.

- Introducción y autenticación: https://endpoint.pe/docs
- Tipo de cambio: https://endpoint.pe/docs/apis/tipo-cambio

## Criterios de la rúbrica y evidencias

| Criterio | Evidencia que se debe preparar |
|---|---|
| Funcionalidad, menú y roles | Recorrido de catálogo, CRUD y navegación con cada rol. |
| Seguridad con roles y menús | Login, permisos de ADMIN/ESTABLECIMIENTO/CONSUMIDOR y prueba de acceso denegado. |
| Crear APIs y consumirlas en otro entorno | La API REST está implementada. Su consumo desde un cliente externo sigue pendiente de evidenciar si no se utiliza Postman; puede demostrarse con un cliente web independiente en HTML/JavaScript. |
| Páginas/API de consulta o mantenimiento e integración con token | Página de tipo de cambio y respuesta `GET /api/tipo-cambio` con token externo configurado. |
| Trabajo individual de Spring con seguridad | Mostrar `SecurityConfig`, `UserDetailsService`, BCrypt y las pruebas de autorización. |
| Trabajo de Spring con API | Explicar controladores REST, DTO, códigos HTTP y consumo desde un cliente externo. |
| Documentación y evidencias | Incluir descripción, modelo relacional, limitaciones, conclusiones, bibliografía y capturas reales. |

## Limitaciones conocidas

- El módulo de pagos administra registros; no procesa cobros bancarios reales.
- El conversor de moneda es informativo, no reemplaza la cotización de una entidad financiera.
- Omitir Postman no afecta el funcionamiento de FoodxEver, pero la rúbrica debe incluir alguna evidencia de consumo de la API desde un entorno distinto al backend.
- La consulta externa depende de la disponibilidad y créditos de endpoint.pe.
- El envío de correos depende de la configuración de Resend. Sin dominio verificado, el modo de prueba solo entrega al correo propietario de la cuenta Resend; esto no sustituye una entrega real al consumidor.
- Las reservas antiguas, creadas antes del control de inventario, mantienen `inventario_descontado=false` y no devuelven stock al cancelarse.

## Entrega

Antes de publicar o comprimir el proyecto, excluye `.git/`, `target/`, `application-local.properties`, `.env` y cualquier credencial o token. Incluye el código fuente, `pom.xml`, wrapper Maven, documentación y colección Postman.
