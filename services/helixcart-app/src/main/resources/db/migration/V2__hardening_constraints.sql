-- HelixCart — Phase 2 Hardening Constraints
-- Adds optimistic locking version column and stock invariants to inventory.
--
-- Backward compatibility:
--   Additive migration; existing rows receive version = 0 and must already
--   satisfy quantity_reserved <= quantity_on_hand and reorder_threshold >= 0.
-- Rollback plan (manual):
--   ALTER TABLE inventory DROP CONSTRAINT IF EXISTS chk_inventory_reserved_lte_on_hand;
--   ALTER TABLE inventory DROP CONSTRAINT IF EXISTS chk_inventory_reorder_threshold_non_negative;
--   ALTER TABLE inventory DROP COLUMN IF EXISTS version;

ALTER TABLE inventory
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE inventory
    ADD CONSTRAINT chk_inventory_reserved_lte_on_hand
        CHECK (quantity_reserved <= quantity_on_hand);

ALTER TABLE inventory
    ADD CONSTRAINT chk_inventory_reorder_threshold_non_negative
        CHECK (reorder_threshold >= 0);
