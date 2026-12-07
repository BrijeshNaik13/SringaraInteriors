package com.shringara.interiors.repository;

import com.shringara.interiors.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import com.shringara.interiors.entity.UserRole;
import com.shringara.interiors.entity.AccountStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {
    java.util.List<User> findAllByRoleAndAccountStatus(UserRole role, AccountStatus status);
    Page<User> findAllByRole(UserRole role, Pageable pageable);
    Page<User> findAllByRoleAndUsernameContainingIgnoreCaseOrRoleAndEmailContainingIgnoreCase(UserRole role1, String name, UserRole role2, String email, Pageable pageable);
    @Query("select u from User u where u.role = :role and (:status is null or u.accountStatus = :status) and (:query is null or lower(u.username) like lower(concat('%',:query,'%')) or lower(u.email) like lower(concat('%',:query,'%')))")
    Page<User> adminCustomers(@Param("role") UserRole role,@Param("status") AccountStatus status,@Param("query") String query,Pageable pageable);
    Optional<User> findByIdAndRole(Long id,UserRole role);
    long countByRole(UserRole role);
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByUsernameIgnoreCase(String username);
}
