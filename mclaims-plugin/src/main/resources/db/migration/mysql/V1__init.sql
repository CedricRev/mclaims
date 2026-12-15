CREATE TABLE IF NOT EXISTS ${prefix}claims (
    id BIGINT NOT NULL PRIMARY KEY,
    parent_id BIGINT NULL,
    world VARCHAR(128) NOT NULL,
    min_x INT NOT NULL,
    min_y INT NOT NULL,
    min_z INT NOT NULL,
    max_x INT NOT NULL,
    max_y INT NOT NULL,
    max_z INT NOT NULL,
    is_3d TINYINT(1) NOT NULL DEFAULT 0,
    owner_uuid CHAR(36) NULL,
    name VARCHAR(48) NULL,
    spawn_x DOUBLE NULL,
    spawn_y DOUBLE NULL,
    spawn_z DOUBLE NULL,
    spawn_yaw FLOAT NULL,
    spawn_pitch FLOAT NULL,
    inherit_nothing TINYINT(1) NOT NULL DEFAULT 0,
    flags_json TEXT NOT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    INDEX idx_${prefix}claims_world (world),
    INDEX idx_${prefix}claims_owner (owner_uuid),
    INDEX idx_${prefix}claims_parent (parent_id)
);

CREATE TABLE IF NOT EXISTS ${prefix}claim_trust (
    claim_id BIGINT NOT NULL,
    target VARCHAR(64) NOT NULL,
    level VARCHAR(16) NOT NULL,
    PRIMARY KEY (claim_id, target)
);

CREATE TABLE IF NOT EXISTS ${prefix}player_data (
    uuid CHAR(36) NOT NULL PRIMARY KEY,
    accrued_blocks INT NOT NULL DEFAULT 0,
    bonus_blocks INT NOT NULL DEFAULT 0,
    visual_enabled TINYINT(1) NOT NULL DEFAULT 1,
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
