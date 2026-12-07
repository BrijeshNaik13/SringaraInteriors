# Frontend

React 18, Vite, JavaScript, React Router, Context API, Lucide, CSS, and the Spring Boot catalog API.

## Commands

- `npm install` installs the frontend dependencies.
- `npm run dev` starts Vite on `http://localhost:5173`.
- `npm run build` creates the production bundle in `dist/`.
- `npm run preview` serves that bundle locally.
- `npx playwright install chromium` installs an isolated Playwright Chromium build (it does not use a personal Chrome profile).
- `npm run test:e2e` runs the customer UI checks in that browser. The backend must be available at `http://127.0.0.1:8080`.
- Set `PLAYWRIGHT_BACKEND_ORIGIN=http://127.0.0.1:8081` to test another local backend port.

Playwright serves the frontend on `127.0.0.1:5174` with a dedicated API proxy. Authentication, profile, order history, and coupon endpoints use synthetic browser fixtures; the registration/login/order tests do not create customer records or payment attempts. Catalogue and store settings use the configured local backend.

## API configuration

For local development, leave `VITE_API_BASE_URL` unset. The centralized API client uses `/api`, and Vite proxies those requests to `http://127.0.0.1:8080`. This keeps browser requests same-origin and avoids CORS mismatches.

For a deployed frontend, set `VITE_API_BASE_URL` to the API base URL ending in `/api`, for example:

```dotenv
VITE_API_BASE_URL=https://api.example.com/api
```

The frontend reads products, categories, and collections from Spring Boot through the `services/` layer. There is no mock catalog fallback. The frontend never connects to MySQL or contains database credentials.
