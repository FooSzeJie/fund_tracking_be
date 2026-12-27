package com.Jayden.personal_finance_tracking_be.category.repository;

import com.Jayden.personal_finance_tracking_be.category.entity.Category;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface CategoryRepository extends JpaRepository<Category, UUID> {

    @EntityGraph(attributePaths = {"user"})
    @Query("SELECT c FROM Category c ORDER BY c.system DESC, c.createdAt ASC, c.name ASC")
    List<Category> findAllWithUser();

    @Query("""
            SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END
            FROM Category c
            WHERE c.system = true
              AND c.archived = false
              AND LOWER(c.name) = LOWER(:name)
              AND (:excludeId IS NULL OR c.id <> :excludeId)
            """)
    boolean existsActiveSystemName(@Param("name") String name, @Param("excludeId") UUID excludeId);

    @Query("""
            SELECT c FROM Category c
            WHERE (c.system = true OR c.user.id = :userId)
              AND (:includeArchived = true OR c.archived = false)
            ORDER BY c.system DESC, c.createdAt ASC, c.name ASC
            """)
    List<Category> findAllAccessibleByUser(
            @Param("userId") UUID userId,
            @Param("includeArchived") boolean includeArchived
    );

    @Query("""
            SELECT c FROM Category c
            WHERE c.id = :categoryId
              AND (c.system = true OR c.user.id = :userId)
            """)
    Optional<Category> findAccessibleById(
            @Param("categoryId") UUID categoryId,
            @Param("userId") UUID userId
    );

    @Query("""
            SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END
            FROM Category c
            WHERE (c.system = true OR c.user.id = :userId)
              AND c.archived = false
              AND LOWER(c.name) = LOWER(:name)
              AND (:excludeId IS NULL OR c.id <> :excludeId)
            """)
    boolean existsActiveNameForUser(
            @Param("userId") UUID userId,
            @Param("name") String name,
            @Param("excludeId") UUID excludeId
    );
}
