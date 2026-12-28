# FulfillIQ Frontend

Editorial-grade React web interface for **FulfillIQ — Multi-Warehouse Order Fulfilment and Inventory Optimization System**.

Built with React, Vite, Tailwind CSS, Axios, React Router, Recharts, and Lucide React, featuring a warm ivory palette, **Times New Roman** typography, restrained accents, smooth accessible motion (`prefers-reduced-motion` supported), and full integration with the deployed Spring Boot + Neon PostgreSQL backend.

## Pages & Features

1. **Overview (`/`)** — Live API/database health status, animated KPI summary (warehouses, products, units available/reserved, orders), warehouse stock distribution chart, order status summary, operational insights derived from live records, and recent orders table.
2. **Warehouses (`/warehouses`)** — View, search, inspect, register, edit, and activate/deactivate fulfilment hubs (soft deactivation preserves historical order references; no hard-delete endpoint exists in the backend).
3. **Products & Inventory (`/inventory`)** — Unified inventory ledger and product catalogue with search, warehouse and low-stock filtering, product creation/editing, and per-warehouse stock adjustment (`PUT /api/inventory`).
4. **Allocation Engine (`/allocation`)** — Dry-run allocation simulator (`POST /api/allocation/preview`) with multi-item basket builder, weighted distance vs. cost score decomposition chart, winner highlight, full candidate ledger, shortage notes, and one-click transfer into Create Order.
5. **Create Order (`/orders/new`)** — Validated customer & multi-item order form with live per-warehouse stock visibility, optional pre-submit allocation preview, transactional order submission (`POST /api/orders`), and allocation confirmation sheet.
6. **Order Ledger (`/orders`)** — Filterable order history (email & status), detailed order drawer with item snapshots and full allocation reasoning, and cancellation confirmation modal (`POST /api/orders/{id}/cancel`) clearly explaining inventory restoration.

## Local Setup

### Prerequisites
- Node.js 20+ and npm 10+

### Install & Run

```bash
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`.

During development, Vite proxies `/api/*` requests to `https://fulfilliq.onrender.com` (configured via `VITE_DEV_PROXY_TARGET` in `.env.development`), avoiding browser CORS errors without modifying the backend.

### Production Build

```bash
npm run build
npm run preview
```

The static production bundle is emitted to `frontend/dist/`.

## Environment Variables

| Variable | Default | Purpose |
|---|---|---|
| `VITE_API_BASE_URL` | `/api` | Base URL used by Axios in [src/api/client.js](./src/api/client.js) |
| `VITE_DEV_PROXY_TARGET` | `https://fulfilliq.onrender.com` | Target backend for Vite's local dev proxy |

Never place database credentials, passwords, or secrets in frontend `.env` files — all Vite `VITE_*` variables are bundled into browser JavaScript.

## CORS & Production Deployment

The deployed backend at `https://fulfilliq.onrender.com` currently does not return `Access-Control-Allow-Origin` headers. You have two clean options when deploying this frontend:

### Option A: Same-Origin Rewrite Proxy (Zero Backend Changes)
Keep `VITE_API_BASE_URL=/api` and add a rewrite rule on your hosting platform:

- **Vercel** (`frontend/vercel.json`):
  ```json
  {
    "rewrites": [
      { "source": "/api/:path*", "destination": "https://fulfilliq.onrender.com/api/:path*" },
      { "source": "/(.*)", "destination": "/index.html" }
    ]
  }
  ```
- **Render Static Site** (also codified in [../render.yaml](../render.yaml)):
  - Build Command: `npm install && npm run build`
  - Publish Directory: `dist` (Root Directory: `frontend`)
  - Environment Variable: `VITE_API_BASE_URL=https://fulfilliq.onrender.com/api` (calls the backend directly so API requests are never rewritten to `/index.html`)
  - Redirects/Rewrites:
    - `/*` → `/index.html` (`Rewrite`) — Render automatically serves existing static assets directly and does not support rewriting to external `https://` URLs.
- **Netlify** (`frontend/public/_redirects`):
  ```text
  /api/*  https://fulfilliq.onrender.com/api/:splat  200
  /*      /index.html                                200
  ```

### Option B: Direct Cross-Origin Calls (Requires Backend CORS Config)
Enable CORS in the Spring Boot backend for your deployed frontend origin(s), redeploy the backend, and set:

```text
VITE_API_BASE_URL=https://fulfilliq.onrender.com/api
```

## API Endpoints Used

| Feature | Method & Route |
|---|---|
| Health | `GET /api/health` |
| Warehouses | `GET /api/warehouses`, `GET /api/warehouses/{id}`, `POST /api/warehouses`, `PUT /api/warehouses/{id}` |
| Products | `GET /api/products`, `POST /api/products`, `PUT /api/products/{id}` |
| Inventory | `GET /api/inventory`, `PUT /api/inventory` |
| Allocation Preview | `POST /api/allocation/preview` |
| Orders | `GET /api/orders`, `GET /api/orders/{id}`, `POST /api/orders`, `POST /api/orders/{id}/cancel` |
