package com.Jayden.personal_finance_tracking_be.group.repository;

import com.Jayden.personal_finance_tracking_be.group.entity.FinanceGroup;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupMode;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface FinanceGroupRepository extends JpaRepository<FinanceGroup, UUID> {

    boolean existsByInviteCode(String inviteCode);

    Optional<FinanceGroup> findByInviteCodeAndModeAndArchivedFalse(String inviteCode, GroupMode mode);
}
