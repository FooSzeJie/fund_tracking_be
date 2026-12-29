package com.Jayden.personal_finance_tracking_be.user.repository;

import com.Jayden.personal_finance_tracking_be.user.entity.User;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByRegistrationRequestId(String registrationRequestId);

    boolean existsByEmailIgnoreCase(String email);
}
