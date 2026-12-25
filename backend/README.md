# Backend

Spring Boot 4.2, Java 21, Spring MVC, Validation, Spring Data JPA/Hibernate, Spring Security, JWT, and MySQL 8 support.

## Local development

The application uses MySQL in every profile. There is no H2 or in-memory database profile. For first-time setup, open PowerShell in this folder and run:

```powershell
Set-ExecutionPolicy -Scope CurrentUser -ExecutionPolicy RemoteSigned
.\setup-backend.ps1
```

The setup script asks for a missing MySQL password using hidden input and generates a JWT secret only when one is missing. It stores those settings in the git-ignored `backend/.env`, outside source code. The same JWT secret is loaded on every restart, so tokens are not invalidated by the launcher.

For normal startup, from this folder run:

```powershell
.\run-backend.ps1
```

The expected database is `shringara_interiors_db` on `localhost:3306`. If it has not been created, apply `database/schema.sql` using MySQL before starting. Health check: `GET http://localhost:8080/api/health`.

The initial REST surface includes database-backed product/category/collection reads and JWT registration/login. Product write operations require `ADMIN`. Cart, orders, payments, and expanded administration remain integration work.

## Email verification and password recovery

`run-backend.ps1` checks for and applies `database/migrations/2026-12-02-auth-challenges.sql` when the `auth_challenges` table is missing. It adds that table only; existing ACTIVE users remain ACTIVE and can continue to sign in. New registrations are INACTIVE until they verify their email. Registration verification emails are sent through Brevo's HTTPS API.

The launcher also applies the additive 2026-12-06 delivery tracking, store settings, and return request migrations when all three tables and the delivery columns are absent. These migrations add tracking fields/history, a singleton settings row, and customer return records; they do not alter existing payment records. If a migration is only partially present, inspect the database before retrying rather than rerunning SQL by hand.

Configure transactional email with `BREVO_API_KEY`, `MAIL_FROM` (a sender address verified in Brevo), and optionally `MAIL_FROM_NAME`. Put these values in the ignored `backend/.env` for local development or in the Render service environment for production. `run-backend.ps1` loads these email settings into the local process. Registration verification and resend return a safe service-unavailable response if delivery fails. Password recovery keeps its generic response to avoid revealing whether an email address has an account. There is no SMTP or Resend fallback. OTP lifetime, resend cooldown, and reset authorization lifetime can be configured with `AUTH_OTP_EXPIRY_MINUTES`, `AUTH_RESEND_COOLDOWN_SECONDS`, and `AUTH_RESET_EXPIRY_MINUTES`.

Authentication endpoints also include `POST /api/auth/verify-email`, `/resend-verification`, `/forgot-password`, `/verify-reset-otp`, and `/reset-password`. Password recovery returns a generic response for unknown addresses.

## Razorpay TEST payments

Configure a matching Razorpay TEST key pair with `RAZORPAY_KEY_ID=rzp_test_...` and `RAZORPAY_KEY_SECRET` in the backend environment or ignored `backend/.env` file. The backend logs a clear error and disables payment endpoints when the TEST pair is missing or the key ID is not a TEST key. The React app receives only the public key ID from `/api/payments/create-order`; the secret stays on the backend. Never mix TEST and LIVE key pairs.

The backend calculates cart prices and delivery from active database products, creates an INR order in paise, verifies the Checkout signature, then fetches the payment from Razorpay and checks its order, currency, amount, and captured status before accepting it. Payment creation returns a short-lived, server-signed verification token bound to that customer and Razorpay order. Only `POST /api/payments/verify` accepts this token without a login JWT; the request still requires the Razorpay signature and server-side captured-payment checks. Other payment, order, customer, and admin endpoints keep their existing authentication rules.

The backend commits a captured payment before attempting order creation. Order creation is transactional and idempotent under a database lock, so a temporary order persistence failure can be retried against the same captured payment without starting another payment. The response includes the actual order; the frontend clears the cart and shows confirmation only after that response arrives. Verification details are held in tab-scoped session storage so a refresh during verification can retry the same attempt. The frontend does not clear the login token for errors from this token-authorized verification request; for other requests it clears the token only after sending it and receiving HTTP 401.

The current integration has no Razorpay webhook. A signed, idempotent webhook remains recommended for recovery if a customer closes the browser before the Checkout callback reaches the frontend; tab-scoped retry only covers a callback already received by the browser. The webhook would need to use the existing payment records and order-creation path rather than introduce a second payment architecture. The Razorpay Java SDK's built-in HTTP client uses a 60-second read/write timeout; provider failures are logged with status and error code, without request bodies or credentials.

`GET /api/health` reports both application and database status. It returns HTTP 503 with `database: DISCONNECTED` when MySQL cannot be reached; it never includes connection details or secrets.

## MySQL profile

These environment variables are configured by `setup-backend.ps1`; do not commit their values:

- `SPRING_PROFILES_ACTIVE=mysql`
- `DB_URL=jdbc:mysql://localhost:3306/shringara_interiors_db?useSSL=false&serverTimezone=UTC`
- `DB_USERNAME`
- `DB_PASSWORD`
- `JWT_SECRET` (at least 32 bytes of high-entropy secret material)

Apply `database/schema.sql` first. The MySQL profile validates the schema rather than altering it. Never use Hibernate schema update in production.

## API overview

- `POST /api/auth/register`
- `POST /api/auth/login`
- `GET /api/products` (category, search, price, stock, status, and sort filters), `GET /api/products/search`, `GET /api/products/category/{categoryId}`, `GET /api/products/{id}`
- `GET /api/categories`
- `GET /api/collections`
- `POST|PUT|DELETE /api/products[/{id}]` (ADMIN)

All customer cart/order/payment APIs are reserved for follow-on implementation. Raw card details are not accepted or persisted.
