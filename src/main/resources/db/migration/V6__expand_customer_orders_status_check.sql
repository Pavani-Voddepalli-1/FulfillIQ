-- V6: Expand legacy V1 customer_orders_status_check constraint non-destructively.
-- Retains all legacy statuses (ALLOCATED, SHIPPED, DELIVERED, CANCELLED) and adds
-- all enterprise OrderStatus lifecycle values so PICKING, PACKED, DISPATCHED,
-- IN_TRANSIT, RETURN_REQUESTED, RETURNED, and RESERVED persist on PostgreSQL/Neon.
-- Does not alter any existing rows or unrelated tables.

ALTER TABLE customer_orders
    DROP CONSTRAINT IF EXISTS customer_orders_status_check;

ALTER TABLE customer_orders
    ADD CONSTRAINT customer_orders_status_check
    CHECK (status IN (
        'ALLOCATED',
        'RESERVED',
        'PICKING',
        'PACKED',
        'SHIPPED',
        'DISPATCHED',
        'IN_TRANSIT',
        'DELIVERED',
        'CANCELLED',
        'RETURN_REQUESTED',
        'RETURNED'
    ));
