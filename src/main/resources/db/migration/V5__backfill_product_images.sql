-- V5: Non-destructive backfill of missing product image URLs.
-- Only populates image_url when NULL or blank; preserves existing product names,
-- prices, descriptions, categories, custom images, inventory, and orders.

UPDATE products
SET image_url = '/assets/product-keyboard.jpg'
WHERE (image_url IS NULL OR TRIM(image_url) = '')
  AND (UPPER(TRIM(sku)) = 'ELEC-KB-01' OR LOWER(name) LIKE '%keyboard%' OR LOWER(sku) LIKE '%keyboard%');

UPDATE products
SET image_url = '/assets/product-mouse.jpg'
WHERE (image_url IS NULL OR TRIM(image_url) = '')
  AND (UPPER(TRIM(sku)) = 'ELEC-MS-02' OR LOWER(name) LIKE '%mouse%' OR LOWER(sku) LIKE '%mouse%');

UPDATE products
SET image_url = '/assets/product-headset.jpg'
WHERE (image_url IS NULL OR TRIM(image_url) = '')
  AND (UPPER(TRIM(sku)) = 'ELEC-HD-03' OR LOWER(name) LIKE '%headset%' OR LOWER(name) LIKE '%headphone%' OR LOWER(sku) LIKE '%headset%');

UPDATE products
SET image_url = '/assets/product-monitor.jpg'
WHERE (image_url IS NULL OR TRIM(image_url) = '')
  AND (UPPER(TRIM(sku)) = 'ELEC-MN-04' OR LOWER(name) LIKE '%monitor%' OR LOWER(name) LIKE '%display%' OR LOWER(sku) LIKE '%monitor%');

UPDATE products
SET image_url = '/assets/product-hub.jpg'
WHERE (image_url IS NULL OR TRIM(image_url) = '')
  AND (UPPER(TRIM(sku)) = 'ACC-HUB-05' OR LOWER(name) LIKE '%hub%' OR LOWER(sku) LIKE '%hub%');

UPDATE products
SET image_url = '/assets/product-laptop.jpg'
WHERE (image_url IS NULL OR TRIM(image_url) = '')
  AND (LOWER(name) LIKE '%laptop%' OR LOWER(sku) LIKE '%laptop%');
