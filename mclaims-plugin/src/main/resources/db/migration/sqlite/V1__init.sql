CREATE TABLE IF NOT EXISTS ${prefix}claims (
    id BIGINT NOT NULL PRIMARY KEY,
    parent_id BIGINT NULL,
    world VARCHAR(128) NOT NULL,
    min_x INTEGER NOT NULL,
    min_y INTEGER NOT NULL,
    min_z INTEGER NOT NULL,
    max_x INTEGER NOT NULL,
    max_y INTEGER NOT NULL,
    max_z INTEGER NOT NULL,
    is_3d INTEGER NOT NULL DEFAULT 0,
    owner_uuid CHAR(36) NULL,
    name VARCHAR(48) NULL,
    spawn_x DOUBLE NULL,
    spawn_y DOUBLE NULL,
    spawn_z DOUBLE NULL,
    spawn_yaw FLOAT NULL,
    spawn_pitch FLOAT NULL,
    inherit_nothing INTEGER NOT NULL DEFAULT 0,
    flags_json TEXT NOT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_${prefix}claims_world ON ${prefix}claims (world);
CREATE INDEX IF NOT EXISTS idx_${prefix}claims_owner ON ${prefix}claims (owner_uuid);
CREATE INDEX IF NOT EXISTS idx_${prefix}claims_parent ON ${prefix}claims (parent_id);

CREATE TABLE IF NOT EXISTS ${prefix}claim_trust (
    claim_id BIGINT NOT NULL,
    target VARCHAR(64) NOT NULL,
    level VARCHAR(16) NOT NULL,
    PRIMARY KEY (claim_id, target)
);

CREATE TABLE IF NOT EXISTS ${prefix}player_data (
    uuid CHAR(36) NOT NULL PRIMARY KEY,
    accrued_blocks INTEGER NOT NULL DEFAULT 0,
    bonus_blocks INTEGER NOT NULL DEFAULT 0,
    visual_enabled INTEGER NOT NULL DEFAULT 1,
    last_seen BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS ${prefix}global_trust (
    owner_uuid CHAR(36) NOT NULL,
    target VARCHAR(64) NOT NULL,
    level VARCHAR(16) NOT NULL,
    PRIMARY KEY (owner_uuid, target)
);

CREATE TABLE IF NOT EXISTS ${prefix}meta (
    meta_key VARCHAR(64) NOT NULL PRIMARY KEY,
    meta_value VARCHAR(255) NOT NULL
);
