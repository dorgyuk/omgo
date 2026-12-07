package io.github.dorgyuk.omgo.auth.token;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 리프레시 토큰 저장과 해시 기반 조회를 제공한다.
 */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
	Optional<RefreshToken> findByTokenHash(String tokenHash);

}
