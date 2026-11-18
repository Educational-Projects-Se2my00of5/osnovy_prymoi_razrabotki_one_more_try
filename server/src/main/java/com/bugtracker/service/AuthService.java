package com.bugtracker.service;

import com.bugtracker.api.dto.AuthResponseDto;
import com.bugtracker.api.dto.LoginDto;
import com.bugtracker.api.dto.RegisterDto;
import com.bugtracker.api.dto.UserDto;
import com.bugtracker.api.error.BusinessException;
import com.bugtracker.config.JwtProperties;
import com.bugtracker.domain.User;
import com.bugtracker.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Регистрация и вход (решение №5: email, никнейм, пароль).
 * Пароли — BCrypt; токены — JWT HS256, subject = идентификатор пользователя.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final JwtProperties jwtProperties;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtEncoder jwtEncoder,
                       JwtProperties jwtProperties) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public UserDto register(RegisterDto dto) {
        String email = dto.email().trim();
        String nickname = dto.nickname().trim();
        if (userRepository.existsByEmail(email)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Пользователь с таким email уже зарегистрирован");
        }
        if (userRepository.existsByNickname(nickname)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Пользователь с таким никнеймом уже зарегистрирован");
        }
        User user = userRepository.save(User.builder()
                .email(email)
                .nickname(nickname)
                .passwordHash(passwordEncoder.encode(dto.password()))
                .build());
        return new UserDto(user.getId(), user.getNickname(), user.getEmail());
    }

    /** Вход по email и паролю; неверные данные — 401 (не раскрываем, что именно неверно). */
    @Transactional(readOnly = true)
    public AuthResponseDto login(LoginDto dto) {
        User user = userRepository.findByEmail(dto.email().trim())
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "Неверный email или пароль"));
        if (!passwordEncoder.matches(dto.password(), user.getPasswordHash())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "Неверный email или пароль");
        }
        return new AuthResponseDto(issueToken(user),
                new UserDto(user.getId(), user.getNickname(), user.getEmail()));
    }

    /** JWT: subject = id пользователя, в claims — nickname и email. */
    private String issueToken(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("bugtracker")
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(jwtProperties.ttlMinutes())))
                .subject(user.getId().toString())
                .claim("nickname", user.getNickname())
                .claim("email", user.getEmail())
                .build();
        Jwt jwt = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims));
        return jwt.getTokenValue();
    }
}
