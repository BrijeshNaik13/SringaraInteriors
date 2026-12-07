-- Existing ACTIVE users remain able to sign in. New registrations are INACTIVE
-- until email verification; no existing users or credentials are changed.
CREATE TABLE auth_challenges (
  challenge_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  token_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  purpose VARCHAR(24) NOT NULL,
  expires_at TIMESTAMP(6) NOT NULL,
  attempt_count INT NOT NULL DEFAULT 0,
  used_at TIMESTAMP(6) NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (challenge_id),
  CONSTRAINT fk_auth_challenges_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT chk_auth_challenges_purpose CHECK (purpose IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET', 'RESET_AUTH')),
  INDEX idx_auth_challenges_user_purpose (user_id, purpose),
  INDEX idx_auth_challenges_expiry (expires_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
