package com.Jayden.personal_finance_tracking_be.group.repository;

import com.Jayden.personal_finance_tracking_be.group.entity.GroupMember;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupMode;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface GroupMemberRepository extends JpaRepository<GroupMember, UUID> {

    @EntityGraph(attributePaths = {"group", "group.owner"})
    @Query("""
            SELECT gm FROM GroupMember gm
            WHERE gm.user.id = :userId
              AND (:mode IS NULL OR gm.group.mode = :mode)
              AND (:includeArchived = true OR gm.group.archived = false)
            ORDER BY gm.group.updatedAt DESC
            """)
    List<GroupMember> findMembershipsForUser(
            @Param("userId") UUID userId,
            @Param("mode") GroupMode mode,
            @Param("includeArchived") boolean includeArchived
    );

    @EntityGraph(attributePaths = {"group", "user"})
    @Query("SELECT gm FROM GroupMember gm")
    List<GroupMember> findAllWithGroupAndUser();

    @EntityGraph(attributePaths = {"user"})
    List<GroupMember> findByGroupIdOrderByJoinedAtAsc(UUID groupId);

    Optional<GroupMember> findByGroupIdAndUserId(UUID groupId, UUID userId);

    boolean existsByGroupIdAndUserId(UUID groupId, UUID userId);

    long countByGroupId(UUID groupId);

    @Query("""
            SELECT gm.group.id, COUNT(gm)
            FROM GroupMember gm
            WHERE gm.group.id IN :groupIds
            GROUP BY gm.group.id
            """)
    List<Object[]> countMembersByGroupIds(@Param("groupIds") Collection<UUID> groupIds);
}
