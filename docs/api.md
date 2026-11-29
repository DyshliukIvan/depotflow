# API and Postman

Base URL: `http://127.0.0.1:18080`. Set request bodies to **Body → raw → JSON**. For authenticated routes set **Authorization → Bearer Token** to the returned `accessToken`.

| Method and path | Example body or query | Success |
| --- | --- | --- |
| POST `/api/auth/login` | `{"username":"admin","password":"YOUR_PASSWORD"}` | 200, access and refresh tokens |
| POST `/api/auth/refresh` | `{"refreshToken":"TOKEN"}` | 200, fresh tokens; previous refresh token consumed |
| POST `/api/auth/logout` | `{"refreshToken":"TOKEN"}` | 204; an already issued access token expires normally |
| POST `/api/users` | `{"username":"operator","password":"YOUR_PASSWORD","role":"WORKER"}` | 201, admin only |
| POST `/api/products` | `{"sku":"PHONE-001","name":"Samsung Galaxy"}` | 201 |
| POST `/api/warehouses` | `{"code":"BA-01","name":"Bratislava"}` | 201 |
| POST `/api/stock-items` | `{"productId":1,"warehouseId":1}` | 201 |
| GET `/api/stock-items/1` | No body | 200 |
| POST `/api/stock-items/1/receive` | `{"quantity":5}`, optional `Idempotency-Key: receive-1` | 200 |
| GET `/api/stock-items/1/movements` | `?type=RECEIVE&page=0&size=20` | 200, newest first |
| POST `/api/orders` | `{"reference":"ORDER-1","stockItemId":1,"quantity":2}` | 201 |
| GET `/api/orders` | `?status=RESERVED&page=0&size=20` | 200 |
| GET `/api/orders/1` | No body | 200 |
| POST `/api/orders/1/pick` | No body | 200 |
| POST `/api/orders/1/ship` | No body | 200 |
| POST `/api/orders/1/cancel` | No body | 200 |
| GET `/api/reports/stock-items/1/movement-totals` | Reporting mode only | 200, eventual totals |

Replace sample IDs with returned IDs. Page sizes are 1–100 and paginated results contain `items`, `page`, and `hasNext`.

An identical order reference and payload replays the same order; changing its stock or quantity gives 409. An identical receive key is scoped to one stock position. Replays return the current representation without reapplying the operation. Without a key, each receive request is a separate operation.

Common errors: 400 (bad JSON or invalid input), 401 (credentials or token missing/invalid), 403 (role not allowed), 404 (route or resource missing), 409 (duplicate, insufficient stock, or invalid state transition). Business failures include a JSON `message`.
