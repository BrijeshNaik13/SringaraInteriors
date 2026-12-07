# Shringara Interiors database design

## 1. Database architecture overview

`shringara_interiors_db` is a normalized MySQL 8+ schema for customer and admin accounts, catalog management, carts, order history, and payment records. It uses InnoDB, `utf8mb4`, unsigned auto-incrementing `BIGINT` primary keys, exact `DECIMAL` currency values, foreign keys, checks, and microsecond timestamps. Spring Boot/JPA is the only application layer that connects to this database.

The executable DDL is in [`schema.sql`](schema.sql). Development catalog fixtures are in [`sample_data.sql`](sample_data.sql). The fixtures intentionally do not create users or password credentials.

## 2. Table list

| Table | Purpose | Primary key | Important foreign keys |
|---|---|---|---|
| `users` | Customer and administrator identity, role, and account state | `user_id` | — |
| `jwt_tokens` | Revocable, expiring token-hash records | `token_id` | `user_id` → `users.user_id` |
| `categories` | Product categories and database-backed cover images | `category_id` | � |
| `products` | Product catalog including price, rating, stock, material, dimensions, care, and feature flags | `product_id` | category to `categories` |
| `product_images` | Multiple product image references and primary-image marker | `product_image_id` | `product_id` → `products.product_id` |
| `collections` | Curated collection metadata served by the REST API | `collection_id` | none |
| `cart_items` | A user's current product quantities | `cart_item_id` | `user_id` → `users.user_id`; `product_id` → `products.product_id` |
| `orders` | Order lifecycle, charged total, and shipping-address snapshot | `order_id` | `user_id` → `users.user_id` |
| `order_items` | Purchased lines with product, SKU, and unit-price snapshots | `order_item_id` | `order_id` → `orders.order_id`; `product_id` → `products.product_id` |
| `payments` | Payment attempts/statuses and gateway reference | `payment_id` | `order_id` → `orders.order_id` |

## 3. Relationship / ER diagram

```text
users 1 ─── N jwt_tokens
users 1 ─── N cart_items N ─── 1 products N ─── 1 categories
users 1 ─── N orders 1 ─── N order_items N ─── 1 products
orders 1 ─── N payments
products 1 ─── N product_images
```

The `orders` to `payments` relationship is one-to-many so that retries and multiple payment records can be represented. Each `order_items` row points to its catalog product for traceability and also stores immutable name/SKU/price snapshots for historical display. Categories have a required one-to-many relationship with products.

## 4. Detailed table design

- **`users`** requires unique username and email, a password hash, `CUSTOMER`/`ADMIN` role, and `ACTIVE`/`INACTIVE`/`LOCKED` state. The application should normalize email/username casing consistently before writes and lookups.
- **`jwt_tokens`** stores a SHA-256 token digest rather than a bearer token. `expires_at` and optional `revoked_at` support expiry and revocation; a user may own multiple token records. The application hashes a presented token before lookup.
- **`categories`** keeps category description and name in one authoritative row. Products require a category.
- **`products`** uses an exact `DECIMAL(12,2)` price, unsigned stock, a unique SKU, and `ACTIVE`/`INACTIVE`/`DRAFT` status. Category deletion is restricted while products refer to it.
- **`product_images`** holds one URL per row. The application marks the first submitted image as primary. A product and image are linked with an indexed foreign key; URLs are unique per product using a prefix index sized for MySQL 8.
- **`cart_items`** stores only user, product, quantity, and timestamps. The unique `(user_id, product_id)` key prevents duplicate product rows for one user's cart.
- **`orders`** records the order total, lifecycle status, and a snapshot of the shipping recipient/address so changes to customer details do not rewrite order history. Status values cover pending through delivery and cancellation.
- **`order_items`** captures product name, SKU, and unit price at purchase. `total_price` is a stored generated column (`quantity * price_per_unit`) to keep line totals consistent. `orders.total_amount` remains the amount captured for the order and is not derived from today's catalog prices.
- **`payments`** is separate from orders and supports multiple attempts, status transitions, method, amount, and an optional gateway reference. It deliberately has no card number, CVV, credential, or raw payment secret fields.

All tables have primary keys. Mutable entities have `created_at` and `updated_at`; immutable token/image/order-line records need only creation time or no independent audit timestamps. MySQL updates `updated_at` automatically. `TIMESTAMP(6)` values are best handled by the application in UTC and by setting the MySQL session timezone to UTC.

## 5. Complete MySQL SQL script

The complete executable schema is [`schema.sql`](schema.sql). It creates and selects the database, then creates tables in dependency order: users/categories, tokens/products, images/cart/orders, order items/payments. Run it with a MySQL 8+ account allowed to create a database. Checks are enforced by MySQL 8.0.16 and later.

## 6. Sample development data

sample_data.sql idempotently seeds six categories, the 20 Shringara products and their image URLs, plus five curated collections. It creates no users or password credentials.

## 7. Normalization explanation

The design follows 3NF where practical. Category facts live in `categories`, while products hold only a category foreign key. Product images are separate rows rather than repeated columns or delimited URLs. Carts store references and quantities rather than copies of product fields. Payment attempts are separate from orders. Historical order lines intentionally repeat a small set of product descriptors as snapshots: these are time-specific facts required to preserve what was purchased, not redundant copies of the current catalog. Shipping details are likewise a deliberate order-time snapshot.

## 8. Index explanation

- Unique indexes on `users.email`, `users.username`, `categories.category_name`, `products.sku`, and `jwt_tokens.token_hash` enforce identity and lookup uniqueness.
- `jwt_tokens(user_id)` and `jwt_tokens(expires_at)` support per-user token listing and expiration cleanup.
- Product indexes on category, name, status, and `(category_id, status)` support common catalog filters. SKU is uniquely indexed for exact lookup.
- `product_images(product_id)` supports loading a product's image gallery; the REST write service marks only the first submitted image as primary.
- `cart_items(user_id, product_id)` supports a user's cart and enforces one row per product; `cart_items(product_id)` supports product-side references/lookups.
- `orders(user_id)`, `orders(order_status)`, and `(user_id, order_date)` support account history, status queues, and user history sorted by date.
- `order_items(order_id)` and `order_items(product_id)` support order detail and product reference queries.
- `payments(order_id)`, `payments(payment_status)`, and `payments(provider_reference)` support payment history, operational status queries, and gateway reconciliation.

Foreign-key and unique constraints create some indexes automatically in MySQL; the explicit indexes cover common query patterns without indexing every field.

## 9. Design decisions

- **Images have their own table** because products can have many images, and one row per URL remains searchable and extensible.
- **Order lines retain price and identity snapshots** because the catalog can change after purchase. The generated line total ensures quantity and unit price agree.
- **JWT records are separate and hashed** to support multiple sessions, expiration, and revocation without storing reusable bearer tokens in plaintext.
- **Category information is not copied into products**; `category_id` points to the single category record.
- **Cart rows reference users and products**; product names, descriptions, and images remain sourced from the catalog until checkout.
- **Payments are separate from orders** because payment attempts, statuses, and gateway references have a distinct lifecycle. No sensitive card data is stored.
- **Deletion behavior protects history**: deleting a user cascades to token and cart rows; product images cascade with product deletion. Product/category/order/payment history is otherwise protected with `RESTRICT`, so the application should deactivate/archive catalog and user records instead of deleting referenced records. Primary keys are immutable (`ON UPDATE RESTRICT`).
- **Spring/JPA compatibility**: scalar `BIGINT` IDs, explicit join-column foreign keys, conventional audit names, and portable `DECIMAL` amounts map cleanly. Map generated `total_price` as read-only/generated in JPA and let MySQL maintain it.

The current schema also stores category cover images, product rating/material/dimensions/care/new/featured fields, and editorial collection metadata. The sample fixture seeds six categories, 20 products with image URLs, and five collections for the REST APIs.

## 10. Final database validation checklist

- [x] Every foreign key points to a table created earlier and uses matching `BIGINT UNSIGNED` keys.
- [x] Required fields use `NOT NULL`; foreign keys have explicit delete/update behavior.
- [x] Products support multiple images; the write API marks the first image as primary.
- [x] Cart rows enforce positive quantities and uniqueness per user/product.
- [x] Orders support multiple line items and multiple payment attempts.
- [x] Order totals and line prices use exact decimals; line price/name/SKU are preserved at purchase time.
- [x] User roles include `CUSTOMER` and `ADMIN`; tokens are stored separately as hashes.
- [x] Payment data is isolated from orders and excludes raw card credentials.
- [x] Checks cover roles, statuses, prices, quantities, and token chronology.
- [x] Catalog sample data has valid category/product/image references and contains no real credentials.
- [x] All tables use InnoDB and `utf8mb4`; DDL order is dependency-safe for MySQL 8+.
