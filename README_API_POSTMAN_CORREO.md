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

## 3. Correo electrónico Gmail

Cuando se registra una reserva en Thymeleaf o por API, `ReservaMailService` intenta enviar:

- Una confirmación al correo del consumidor.
- Una notificación al correo administrativo.

Variables requeridas:

```text
MAIL_ENABLED=true
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=tu-cuenta@gmail.com
MAIL_PASSWORD=CONTRASENA_DE_APLICACION
MAIL_FROM=tu-cuenta@gmail.com
FOODXEVER_NOTIFICATIONS_EMAIL=correo-administrativo@gmail.com
```

Usa una contraseña de aplicación de Google y mantén ese valor privado. `MAIL_FROM` debe corresponder a la cuenta remitente configurada en `MAIL_USERNAME`. Si falla SMTP, la reserva sigue guardada y el error aparece en los logs; se intenta el correo al consumidor y al administrador de manera independiente.

## 4. Activación de cuentas de establecimiento

El administrador crea el establecimiento desde `/establecimientos/nuevo`. El correo ingresado se utiliza también como usuario de acceso. FoodxEver crea la cuenta con rol `ESTABLECIMIENTO`, la vincula al negocio y envía un enlace de activación de un solo uso, válido durante 24 horas. El responsable establece su propia contraseña en `/activar-cuenta`; la contraseña nunca se envía por correo.

Para establecimientos anteriores a esta funcionalidad, el administrador puede generar o reenviar el enlace desde la lista `/establecimientos`. Si el correo no se envía, configura SMTP y pulsa de nuevo **Crear cuenta y enviar activación** o **Reenviar activación**.

En Railway define `FOODXEVER_BASE_URL` con la URL pública HTTPS de FoodxEver. En local el valor por defecto es `http://localhost:8080`.

## 5. Pruebas para la exposición

1. `GET /api/productos`: mostrar JSON desde Postman.
2. `GET /api/establecimientos`: mostrar JSON desde Postman.
3. `GET /api/tipo-cambio`: mostrar datos de SUNAT con token configurado.
4. `POST /api/reservas`: iniciar sesión con consumidor y reservar una cantidad pequeña.
5. Comprobar en Thymeleaf o PostgreSQL que el stock disminuyó y que existe la reserva.
6. `GET /api/reservas/mias`: comprobar que devuelve solo las reservas del consumidor autenticado.
7. `GET /api/reservas/{id}`: comprobar el acceso del propietario y que otra cuenta no puede ver la reserva.
8. Revisar el correo recibido por el consumidor y el aviso administrativo.
