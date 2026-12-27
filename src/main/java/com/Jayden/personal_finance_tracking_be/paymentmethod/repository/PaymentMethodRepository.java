package com.Jayden.personal_finance_tracking_be.paymentmethod.repository;

import com.Jayden.personal_finance_tracking_be.paymentmethod.entity.PaymentMethod;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentMethodRepository extends JpaRepository<PaymentMethod, UUID> {

    @EntityGraph(attributePaths = {"user"})
    @Query("SELECT pm FROM PaymentMethod pm ORDER BY pm.system DESC, pm.createdAt ASC, pm.name ASC")
    List<PaymentMethod> findAllWithUser();

    @Query("""
            SELECT CASE WHEN COUNT(pm) > 0 THEN true ELSE false END
            FROM PaymentMethod pm
            WHERE pm.system = true
              AND pm.archived = false
              AND LOWER(pm.name) = LOWER(:name)
              AND (:excludeId IS NULL OR pm.id <> :excludeId)
            """)
    boolean existsActiveSystemName(@Param("name") String name, @Param("excludeId") UUID excludeId);

    @Query("""
            SELECT pm FROM PaymentMethod pm
            WHERE (pm.system = true OR pm.user.id = :userId)
              AND (:includeArchived = true OR pm.archived = false)
            ORDER BY pm.system DESC, pm.createdAt ASC, pm.name ASC
            """)
    List<PaymentMethod> findAllAccessibleByUser(
            @Param("userId") UUID userId,
            @Param("includeArchived") boolean includeArchived
    );

    @Query("""
            SELECT pm FROM PaymentMethod pm
            WHERE pm.id = :paymentMethodId
              AND (pm.system = true OR pm.user.id = :userId)
            """)
    Optional<PaymentMethod> findAccessibleById(
            @Param("paymentMethodId") UUID paymentMethodId,
            @Param("userId") UUID userId
    );

    @Query("""
            SELECT CASE WHEN COUNT(pm) > 0 THEN true ELSE false END
            FROM PaymentMethod pm
            WHERE (pm.system = true OR pm.user.id = :userId)
              AND pm.archived = false
              AND LOWER(pm.name) = LOWER(:name)
              AND (:excludeId IS NULL OR pm.id <> :excludeId)
            """)
    boolean existsActiveNameForUser(
            @Param("userId") UUID userId,
            @Param("name") String name,
            @Param("excludeId") UUID excludeId
    );
}
