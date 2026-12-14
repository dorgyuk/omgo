package io.github.dorgyuk.omgo.auth.google;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.dorgyuk.omgo.auth.AuthResult;
import io.github.dorgyuk.omgo.auth.token.JwtProvider;
import io.github.dorgyuk.omgo.auth.token.RefreshTokenService;
import io.github.dorgyuk.omgo.global.exception.AppException;
import io.github.dorgyuk.omgo.global.exception.ErrorCode;
import io.github.dorgyuk.omgo.user.User;
import io.github.dorgyuk.omgo.user.UserRepository;
import lombok.RequiredArgsConstructor;

/**
 * Google 인증을 통과한 신규 사용자의 가입을 처리하고 토큰을 발급한다.
 */
@Service
@RequiredArgsConstructor
public class GoogleAuthService {

	private final UserRepository userRepository;
	private final RefreshTokenService refreshTokenService;
	private final JwtProvider jwtProvider;

	/**
	 * Google 사용자 식별자와 닉네임으로 사용자를 저장하고 토큰을 발급한다.
	 *
	 * @param nickname 사용자가 정한 닉네임
	 * @param googleId 검증한 signupToken에서 읽은 Google 사용자 식별자
	 * @throws AppException 같은 Google 계정으로 이미 가입했으면 {@code ACCOUNT_ALREADY_EXISTS},
	 *                      닉네임이 이미 있으면 {@code NICKNAME_ALREADY_EXISTS}. 닉네임은 대소문자를 구분하지 않는다.
	 */
	@Transactional
	public AuthResult signup(String nickname, String googleId) {
		if (userRepository.existsByGoogleId(googleId)) {
			throw new AppException(ErrorCode.ACCOUNT_ALREADY_EXISTS);
		}
		if (userRepository.existsByNicknameIgnoreCase(nickname)) {
			throw new AppException(ErrorCode.NICKNAME_ALREADY_EXISTS);
		}

		User user = new User(nickname, googleId);
		userRepository.save(user);

		String refreshToken = refreshTokenService.issue(user);
		String accessToken = jwtProvider.createAccessToken(user.getId());

		return new AuthResult(user, accessToken, refreshToken);
	}
}
