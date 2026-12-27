-- Configurable online FX rate auto-sync settings (singleton row id = 1)
CREATE TABLE exchange_sync_config (
    id                INTEGER                     PRIMARY KEY CHECK (id = 1),
    enabled           BOOLEAN                     NOT NULL DEFAULT TRUE,
    schedule_mode     VARCHAR(20)                 NOT NULL DEFAULT 'DAILY_TIME'
        CHECK (schedule_mode IN ('DAILY_TIME', 'INTERVAL_HOURS')),
    daily_time        VARCHAR(5)                  NOT NULL DEFAULT '08:00',
    interval_hours    INTEGER                     NOT NULL DEFAULT 6
        CHECK (interval_hours >= 1 AND interval_hours <= 168),
    timezone          VARCHAR(64)                 NOT NULL DEFAULT 'Asia/Kuala_Lumpur',
    source_url        VARCHAR(255)                NOT NULL DEFAULT 'https://open.er-api.com/v6/latest/MYR',
    last_synced_at    TIMESTAMP WITH TIME ZONE    NULL,
    last_sync_status  VARCHAR(20)                 NOT NULL DEFAULT 'NEVER'
        CHECK (last_sync_status IN ('NEVER', 'SUCCESS', 'FAILED')),
    last_sync_message VARCHAR(255)                NULL,
    updated_at        TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL
);

INSERT INTO exchange_sync_config (
    id, enabled, schedule_mode, daily_time, interval_hours, timezone, source_url, last_sync_status
) VALUES (
    1, TRUE, 'DAILY_TIME', '08:00', 6, 'Asia/Kuala_Lumpur', 'https://open.er-api.com/v6/latest/MYR', 'NEVER'
);
