package com.Jayden.personal_finance_tracking_be.exchange.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "exchange_sync_config")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExchangeSyncConfig {

    public static final int SINGLETON_ID = 1;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private Integer id;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Enumerated(EnumType.STRING)
    @Column(name = "schedule_mode", nullable = false, length = 20)
    private ExchangeSyncScheduleMode scheduleMode;

    /** 24-hour local time (HH:mm) used when scheduleMode == DAILY_TIME. */
    @Column(name = "daily_time", nullable = false, length = 5)
    private String dailyTime;

    /** Hours between automatic fetches (1..168) used when scheduleMode == INTERVAL_HOURS. */
    @Column(name = "interval_hours", nullable = false)
    private int intervalHours;

    @Column(name = "timezone", nullable = false, length = 64)
    private String timezone;

    @Column(name = "source_url", nullable = false, length = 255)
    private String sourceUrl;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    @Column(name = "last_sync_status", nullable = false, length = 20)
    private String lastSyncStatus;

    @Column(name = "last_sync_message", length = 255)
    private String lastSyncMessage;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
