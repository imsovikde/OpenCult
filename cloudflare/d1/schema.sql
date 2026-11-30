-- OpenCult Bring-Your-Own-Database (BYOD) Cloudflare D1 Schema (SQLite dialect)
-- Apply locally or remotely with:
--   wrangler d1 execute opencult-byod --file=./cloudflare/d1/schema.sql

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS household_profiles (
    id TEXT PRIMARY KEY,
    account_id TEXT NOT NULL,
    display_name TEXT NOT NULL,
    avatar_color TEXT NOT NULL DEFAULT '#2185F7',
    biological_sex TEXT NOT NULL CHECK (biological_sex IN ('male', 'female')),
    birth_date TEXT NOT NULL,
    height_cm REAL NOT NULL CHECK (height_cm BETWEEN 50.0 AND 260.0),
    activity_level TEXT NOT NULL DEFAULT 'moderate',
    athlete_mode INTEGER NOT NULL DEFAULT 0 CHECK (athlete_mode IN (0, 1)),
    auto_match_window_kg REAL NOT NULL DEFAULT 2.50,
    target_weight_kg REAL,
    target_body_fat_pct REAL,
    is_primary_hc_user INTEGER NOT NULL DEFAULT 0 CHECK (is_primary_hc_user IN (0, 1)),
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at_ms INTEGER NOT NULL,
    updated_at_ms INTEGER NOT NULL,
    deleted_at_ms INTEGER
);

CREATE INDEX IF NOT EXISTS idx_d1_profiles_account_updated
    ON household_profiles (account_id, updated_at_ms DESC);

CREATE TABLE IF NOT EXISTS scale_devices (
    id TEXT PRIMARY KEY,
    account_id TEXT NOT NULL,
    ble_mac_or_id TEXT NOT NULL,
    advertised_name TEXT NOT NULL,
    model_tier TEXT NOT NULL CHECK (model_tier IN ('cult_pro_8e', 'cult_bf01_4e', 'generic_ble')),
    electrode_count INTEGER NOT NULL CHECK (electrode_count IN (4, 8)),
    firmware_notes TEXT,
    last_battery_pct INTEGER,
    last_seen_at_ms INTEGER,
    created_at_ms INTEGER NOT NULL,
    updated_at_ms INTEGER NOT NULL,
    deleted_at_ms INTEGER,
    UNIQUE (account_id, ble_mac_or_id)
);

CREATE INDEX IF NOT EXISTS idx_d1_devices_account_updated
    ON scale_devices (account_id, updated_at_ms DESC);

CREATE TABLE IF NOT EXISTS measurements (
    id TEXT PRIMARY KEY,
    account_id TEXT NOT NULL,
    profile_id TEXT NOT NULL REFERENCES household_profiles(id) ON DELETE CASCADE,
    scale_device_id TEXT REFERENCES scale_devices(id) ON DELETE SET NULL,
    measured_at_ms INTEGER NOT NULL,
    local_date TEXT NOT NULL,
    source TEXT NOT NULL,
    assignment_state TEXT NOT NULL DEFAULT 'confirmed' CHECK (assignment_state IN ('confirmed', 'pending_review')),
    weight_kg REAL NOT NULL CHECK (weight_kg BETWEEN 2.0 AND 400.0),
    heart_rate_bpm INTEGER,
    impedance_50khz_ohm REAL,
    impedance_high_ohm REAL,
    metrics_json TEXT NOT NULL DEFAULT '{}',
    provenance_json TEXT NOT NULL DEFAULT '{}',
    notes TEXT,
    mutation_id TEXT NOT NULL,
    created_at_ms INTEGER NOT NULL,
    updated_at_ms INTEGER NOT NULL,
    deleted_at_ms INTEGER
);

CREATE INDEX IF NOT EXISTS idx_d1_measurements_account_updated
    ON measurements (account_id, updated_at_ms DESC);

CREATE INDEX IF NOT EXISTS idx_d1_measurements_profile_measured
    ON measurements (profile_id, measured_at_ms DESC);

CREATE TABLE IF NOT EXISTS raw_ble_packets (
    id TEXT PRIMARY KEY,
    account_id TEXT NOT NULL,
    measurement_id TEXT NOT NULL REFERENCES measurements(id) ON DELETE CASCADE,
    seq_no INTEGER NOT NULL CHECK (seq_no >= 0),
    characteristic_uuid TEXT NOT NULL,
    packet_type_hex TEXT NOT NULL,
    payload_hex TEXT NOT NULL,
    checksum_valid INTEGER,
    decoded_impedances_json TEXT NOT NULL DEFAULT '[]',
    captured_at_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_d1_raw_packets_measurement
    ON raw_ble_packets (measurement_id, seq_no);

CREATE TABLE IF NOT EXISTS health_connect_sync_ledger (
    id TEXT PRIMARY KEY,
    account_id TEXT NOT NULL,
    measurement_id TEXT NOT NULL REFERENCES measurements(id) ON DELETE CASCADE,
    hc_record_type TEXT NOT NULL,
    client_record_id TEXT NOT NULL,
    client_record_version INTEGER NOT NULL DEFAULT 1,
    hc_record_uid TEXT,
    sync_status TEXT NOT NULL CHECK (sync_status IN ('pending', 'synced', 'deleted', 'failed')),
    last_error TEXT,
    synced_at_ms INTEGER,
    updated_at_ms INTEGER NOT NULL,
    UNIQUE (account_id, client_record_id)
);
