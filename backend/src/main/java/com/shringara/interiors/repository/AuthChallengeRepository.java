package com.shringara.interiors.repository;

import com.shringara.interiors.entity.AuthChallenge;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface AuthChallengeRepository extends JpaRepository<AuthChallenge, Long> {
    Optional<AuthChallenge> findFirstByUser_IdAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(Long userId, AuthChallenge.Purpose purpose);
    Optional<AuthChallenge> findFirstByUser_EmailIgnoreCaseAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(String email, AuthChallenge.Purpose purpose);
    Optional<AuthChallenge> findByTokenHashAndPurposeAndUsedAtIsNull(String hash, AuthChallenge.Purpose purpose);
    boolean existsByUser_IdAndPurposeAndUsedAtIsNotNull(Long userId, AuthChallenge.Purpose purpose);
}
