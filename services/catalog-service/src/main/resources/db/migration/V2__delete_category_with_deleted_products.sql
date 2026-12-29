-- A deleted product stays in the table (ADR 0012), but it must not keep its category alive:
-- when the category is deleted, the product is left without one.
-- The check allows it only for deleted products, so a category with any other product cannot be deleted.
ALTER TABLE product
    ALTER COLUMN category_id DROP NOT NULL,
    DROP CONSTRAINT product_category_id_fkey,
    ADD CONSTRAINT fk_product_category FOREIGN KEY (category_id) REFERENCES category(id) ON DELETE SET NULL,
    ADD CONSTRAINT ck_product_category CHECK (category_id IS NOT NULL OR deleted_at IS NOT NULL);
