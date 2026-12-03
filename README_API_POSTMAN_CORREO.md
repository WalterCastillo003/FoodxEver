# FoodxEver — API REST, Postman, tipo de cambio y correo

Este documento describe la integración adicional de FoodxEver para la presentación final. La aplicación visual sigue siendo Spring Boot + Thymeleaf; Postman actúa como cliente externo para demostrar el consumo de la API.

## 1. Endpoints de FoodxEver

| Método | Ruta | Autorización | Finalidad |
|---|---|---|---|
| GET | `/api/productos` | Pública | Productos activos con stock. |
| GET | `/api/productos/{id}` | Pública | Detalle de producto disponible. |
| GET | `/api/establecimientos` | Pública | Establecimientos activos. |
| POST | `/api/reservas` | `CONSUMIDOR` por HTTP Basic | Crea reserva y descuenta stock. |
| GET | `/api/reservas/mias` | `CONSUMIDOR` o `ADMIN` por HTTP Basic | Reservas propias de la cuenta. |
| GET | `/api/reservas/{id}` | Propietario o `ADMIN` por HTTP Basic | Detalle de reserva. |
| GET | `/api/tipo-cambio` | Pública | Tipo de cambio SUNAT a través del backend. |

### Crear reserva desde Postman

- Método: `POST`
- URL local: `http://localhost:8080/api/reservas`
- Authorization: Basic Auth, con correo y contraseña de una cuenta `CONSUMIDOR`.
- Header: `Content-Type: application/json`.
- Body:

```json
{
  "productoId": 1,
  "cantidad": 2
}
```

Respuesta esperada: `201 Created` con el DTO de la reserva. Si no hay stock, producto o disponibilidad, se devuelve `409 Conflict`. El precio y total se calculan en el backend, no se reciben del cliente.

### Colección incluida

Importa `Postman/FoodxEver.postman_collection.json`. Completa las variables `baseUrl`, `productoId`, `cantidad`, `consumidorCorreo` y `consumidorPassword`. Ejecuta las peticiones de consulta antes de registrar reservas para identificar un producto con stock.

## 2. Servicio externo de tipo de cambio SUNAT

- Proveedor: endpoint.pe.
- Endpoint del proveedor: `GET https://api.endpoint.pe/v1/tipo-cambio`.
- Autenticación: `Authorization: Bearer TU_TOKEN`.
- La respuesta incluye `fecha`, `moneda`, `compra`, `venta` y `fuente`.
- La aplicación conserva el resultado en caché durante 30 minutos.

La clave se configura en el servidor mediante `FOODXEVER_API_TOKEN`. Nunca se coloca en JavaScript, Thymeleaf, Postman, GitHub o documentación. La página de FoodxEver es `/tipo-cambio` y el endpoint propio es `/api/tipo-cambio`.

Pasos: crear y verificar una cuenta en endpoint.pe, generar una API key en el panel y establecer la variable `FOODXEVER_API_TOKEN`. El proveedor documenta un cupo inicial de 150 consultas gratuitas mensuales por cuenta nueva y un crédito por consulta con resultado. Verifica el plan actual antes de desplegar.

## 3. Correo electrónico con Resend

Cuando se registra una reserva desde Thymeleaf o desde la API, `ReservaMailService` intenta enviar una confirmación al consumidor y una notificación al correo administrativo previsto. `CuentaEstablecimientoMailService` utiliza el mismo proveedor para enviar enlaces de activación. La integración utiliza `POST https://api.resend.com/emails` mediante HTTPS.

### Modo de prueba sin dominio propio

Resend limita `onboarding@resend.dev` a mensajes de prueba dirigidos al correo propietario de la cuenta Resend. FoodxEver implementa `RESEND_TEST_MODE=true` para redirigir tanto las activaciones como las notificaciones a `RESEND_TEST_RECIPIENT`. El asunto y el cuerpo incluyen el destinatario real previsto, para poder identificar qué mensaje se está probando.

Variables requeridas para pruebas:

```text
MAIL_ENABLED=true
RESEND_API_KEY=re_...
RESEND_FROM=FoodxEver <onboarding@resend.dev>
RESEND_TEST_MODE=true
RESEND_TEST_RECIPIENT=correo_de_la_cuenta_resend@example.com
FOODXEVER_NOTIFICATIONS_EMAIL=correo-administrativo-previsto@example.com
FOODXEVER_BASE_URL=https://tu-dominio-publico.up.railway.app
```

La dirección `RESEND_TEST_RECIPIENT` debe coincidir con el correo propietario de la cuenta Resend. En este modo el email de activación llega al buzón de pruebas, no al responsable del establecimiento. El enlace de un solo uso incluido en ese mensaje permite comprobar manualmente el flujo de activación en el entorno de prueba.

### Envío a destinatarios reales

Para enviar a consumidores y establecimientos distintos del propietario de Resend, se necesita añadir y verificar un dominio propio en Resend. Después se configura `RESEND_FROM` con una dirección de ese dominio y `RESEND_TEST_MODE=false`. No desactives el modo de prueba antes de que Resend muestre el dominio como verificado.

Una falla de Resend no cancela una reserva ni revierte el descuento de inventario. Se registra el error HTTP del proveedor en los logs.

## 4. Activación de cuentas de establecimiento

El administrador crea el establecimiento desde `/establecimientos/nuevo`. El correo ingresado se utiliza también como usuario de acceso. FoodxEver crea la cuenta con rol `ESTABLECIMIENTO`, la vincula al negocio y envía un enlace de activación de un solo uso, válido durante 24 horas. El responsable establece su propia contraseña en `/activar-cuenta`; la contraseña nunca se envía por correo.

Para establecimientos anteriores a esta funcionalidad, el administrador puede generar o reenviar el enlace desde la lista `/establecimientos`. Si Resend no acepta el correo, revisa `RESEND_API_KEY`, `RESEND_TEST_RECIPIENT` y los logs, y pulsa de nuevo **Crear cuenta y enviar activación** o **Reenviar activación**. En modo de prueba, el mensaje llega solo al buzón de pruebas de Resend.

En Railway define `FOODXEVER_BASE_URL` con la URL pública HTTPS de FoodxEver. En local el valor por defecto es `http://localhost:8080`.

## 5. Pruebas para la exposición

1. `GET /api/productos`: mostrar JSON desde Postman.
2. `GET /api/establecimientos`: mostrar JSON desde Postman.
3. `GET /api/tipo-cambio`: mostrar datos de SUNAT con token configurado.
4. `POST /api/reservas`: iniciar sesión con consumidor y reservar una cantidad pequeña.
5. Comprobar en Thymeleaf o PostgreSQL que el stock disminuyó y que existe la reserva.
6. `GET /api/reservas/mias`: comprobar que devuelve solo las reservas del consumidor autenticado.
7. `GET /api/reservas/{id}`: comprobar el acceso del propietario y que otra cuenta no puede ver la reserva.
8. En modo de prueba, revisar en `RESEND_TEST_RECIPIENT` los dos mensajes marcados con el destinatario previsto. Para producción, verificar un dominio y desactivar el modo de prueba.
