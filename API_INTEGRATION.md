# Ambergris backend integration

This application currently uses Spring MVC/Thymeleaf, not a business REST API. Business screens submit forms to MVC controllers and read Oracle through services. `/api/test-db` is a diagnostic JSON endpoint enabled only under Spring profile `demo` and restricted to ADMIN/MANAGER; other `/api/**` routes are denied by default.

| Module | Existing server routes | State / missing backend work |
|---|---|---|
| M03 Authentication | `GET/POST /login`, `POST /logout`, `GET /register` | Login, BCrypt and Spring Security work. Registration is preview only; secure invitation/account creation route is missing. |
| M01 Categories | `GET /categories`, `/categories/new`, `/{id}/edit`; POST create/update/activate/deactivate | Existing CRUD; keep server validation and CSRF. |
| M02 Menu | `GET /menu-items`, `/menu-items/new`, `/{id}/edit`; POST create/update/activate/deactivate | Existing CRUD; physical deletion is not exposed. |
| M04 Tables | `GET /tables` | Status display works; create/edit/deactivate routes are missing. |
| M05 Customers | `GET /customers`, `/customers/new`, `/{id}/edit`; POST create/update/activate/deactivate | Existing CRUD. |
| M06 Employees/users | `GET /employees`, `GET /users` | Read only. Staff and account administration routes are missing. |
| M07 Reservations | `GET /reservations`, `/reservations/new`, `/{id}/edit`; POST create/update/confirm/cancel; `GET /sessions/new?reservationId={id}` | Confirmed reservation can check in through a session form. Admission transaction sets `CHECKED_IN`; close sets `COMPLETED`. Date/status filters remain missing. |
| M08 Sessions | `GET /sessions`, `/sessions/new`, `/sessions/{id}`; `POST /sessions`, `/sessions/{id}/close` | Walk-in and reservation admission, live table/staff selection, detail, and paid-bill close work through Oracle. Open and close require ADMIN/MANAGER/WAITER plus CSRF. Full payment in M10 now closes the session in the same transaction. |
| M09 Orders | `GET /orders`, `GET/POST /sessions/{id}/orders`, `POST /sessions/{id}/orders/{orderId}/items/{itemId}/status`, `POST /sessions/{id}/orders/{orderId}/cancel` | Session POS reads live active/available menu and order history; submit snapshots DB name/price/unit into `ORDERS` and `ORDER_ITEMS` in one transaction. Item status and cancel follow Oracle CHECK states. Writes require ADMIN/MANAGER or assigned WAITER; PREPARING/READY also allow KITCHEN. All POST routes retain CSRF. Generic `/orders` remains a read-only list. |
| M10 Bills/payments | `GET /bills`, `GET /sessions/{id}/bill/new`, `POST /sessions/{id}/bill`, `GET /bills/{id}`, `GET /bills/{id}/print`, `POST /bills/{id}/payments` | Oracle-backed bill list, one invoice per active session, amount adjustments, payment history and print view. Issue requires all non-cancelled items served; prices come from order snapshots. CASH and BANK_TRANSFER are stored as SUCCESS with unique references. Full payment updates bill, closes session and releases table in one transaction; concurrent requests lock the session and bill. ADMIN/MANAGER/CASHIER only; POST uses CSRF. Tax/discount rates are not inferred from Stitch samples; authorized users enter amounts explicitly. |
| M11 Dashboard/reports | `GET /dashboard`, `GET /reports` | Oracle-backed summaries and Chart.js exist. |

Search and page parameters exist on generic module lists. Domain-specific filters, sorting and more detailed pagination require controller/service support before UI controls can be enabled. No frontend-to-Oracle connection is used.
