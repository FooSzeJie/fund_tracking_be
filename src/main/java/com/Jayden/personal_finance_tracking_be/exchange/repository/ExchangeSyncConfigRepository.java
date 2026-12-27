package com.Jayden.personal_finance_tracking_be.exchange.repository;

import com.Jayden.personal_finance_tracking_be.exchange.entity.ExchangeSyncConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ExchangeSyncConfigRepository extends JpaRepository<ExchangeSyncConfig, Integer> {
}
