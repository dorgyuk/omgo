package io.github.dorgyuk.omgo.auth;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.dorgyuk.omgo.auth.token.JwtProvider;
import io.github.dorgyuk.omgo.auth.token.RefreshTokenService;
import io.github.dorgyuk.omgo.global.exception.AppException;
import io.github.dorgyuk.omgo.global.exception.ErrorCode;
import io.github.dorgyuk.omgo.user.User;
import io.github.dorgyuk.omgo.user.UserRepository;
import lombok.RequiredArgsConstructor;

/**
 * 이메일·비밀번호 가입·로그인과 리프레시 토큰을 이용한 재발급을 처리하고 토큰을 발급하며, 로그아웃 시 리프레시 토큰을 무효화한다.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtProvider jwtProvider;
	private final RefreshTokenService refreshTokenService;

	/**
	 * 비밀번호를 해싱해 사용자를 저장하고 토큰을 발급한다.
	 *
	 * @throws AppException 이메일이 이미 있으면 {@code EMAIL_ALREADY_EXISTS},
	 *                      닉네임이 이미 있으면 {@code NICKNAME_ALREADY_EXISTS}. 둘 다 대소문자를 구분하지 않는다.
	 */
	@Transactional
	public AuthResult signup(String email, String password, String nickname) {
		// 이메일 중복 검사
		if (userRepository.existsByEmailIgnoreCase(email)) {
			throw new AppException(ErrorCode.EMAIL_ALREADY_EXISTS);
		}
		// 닉네임 중복 검사
		if (userRepository.existsByNicknameIgnoreCase(nickname)) {
			throw new AppException(ErrorCode.NICKNAME_ALREADY_EXISTS);
		}

		// 비밀번호 해싱 후 DB에 저장
		String passwordHash = passwordEncoder.encode(password);
		User user = new User(email, passwordHash, nickname);
		userRepository.save(user);

		String accessToken = jwtProvider.createAccessToken(user.getId());
		String refreshToken = refreshTokenService.issue(user);

		return new AuthResult(user, accessToken, refreshToken);
	}

	/**
	 * 이메일(대소문자 무시)과 비밀번호를 확인하고 토큰을 발급한다.
	 *
	 * @throws AppException 이메일이 없거나 비밀번호가 틀리면 {@code INVALID_CREDENTIALS}.
	 *                      어느 쪽이 틀렸는지는 드러내지 않는다.
	 */
	@Transactional
	public AuthResult login(String email, String password) {
		// DB에서 유저 확인
		User user = userRepository.findByEmailIgnoreCase(email)
			.orElseThrow(() -> new AppException(ErrorCode.INVALID_CREDENTIALS));

		// 비밀번호 검사
		if (!passwordEncoder.matches(password, user.getPasswordHash())) {
			throw new AppException(ErrorCode.INVALID_CREDENTIALS);
		}

		// 토큰 생성
		String accessToken = jwtProvider.createAccessToken(user.getId());
		String refreshToken = refreshTokenService.issue(user);

		return new AuthResult(user, accessToken, refreshToken);
	}

	/**
	 * 해당 로그인의 리프레시 토큰을 무효화한다. 같은 사용자의 다른 로그인 토큰은 유지한다.
	 * 토큰이 없거나 이미 무효인 경우에도 예외 없이 끝난다.
	 *
	 * @param refreshToken 리프레시 토큰 원문. 쿠키가 없으면 {@code null}
	 */
	@Transactional
	public void logout(String refreshToken) {
		refreshTokenService.revoke(refreshToken);
	}

	/**
	 * 리프레시 토큰을 사용해 무효화하고, 같은 사용자에게 새 액세스 토큰과 리프레시 토큰을 발급한다.
	 * 새 리프레시 토큰의 유효기간은 발급 시점부터 다시 7일이다.
	 *
	 * @param token 리프레시 토큰 원문. 쿠키가 없으면 {@code null}
	 * @throws AppException 토큰이 없거나 저장되지 않은 토큰이면 {@code INVALID_TOKEN},
	 *                      만료된 토큰이면 {@code EXPIRED_TOKEN}
	 */
	@Transactional
	public AuthResult refresh(String token) {
		if (token == null) {
			throw new AppException(ErrorCode.INVALID_TOKEN);
		}

		User user = refreshTokenService.consume(token);

		String accessToken = jwtProvider.createAccessToken(user.getId());
		String refreshToken = refreshTokenService.issue(user);

		return new AuthResult(user, accessToken, refreshToken);
	}
}
