package com.fulfilliq.repository;

import com.fulfilliq.entity.AccountStatus;
import com.fulfilliq.entity.Role;
import com.fulfilliq.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<User> findByRoleOrderByFullNameAsc(Role role);
    List<User> findByStatusOrderByCreatedAtDesc(AccountStatus status);
    List<User> findAllByOrderByCreatedAtDesc();
    long countByRoleAndStatus(Role role, AccountStatus status);
}
