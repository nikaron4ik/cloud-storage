package gsu.cloudstorage.server.auth;

import gsu.cloudstorage.api.dto.ErrorCode;
import gsu.cloudstorage.api.dto.TokenPair;
import gsu.cloudstorage.server.common.ConflictException;
import gsu.cloudstorage.server.common.UnauthorizedException;
import gsu.cloudstorage.server.user.User;
import gsu.cloudstorage.server.user.UserRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final long defaultQuotaBytes;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       RefreshTokenRepository refreshTokenRepository,
                       @Value("${storage.default-quota-bytes}") long defaultQuotaBytes) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.defaultQuotaBytes = defaultQuotaBytes;
    }

    @Transactional
    public TokenPair register(String email, String rawPassword, String displayName) {

        if (userRepository.existsByEmail(email)) {
            throw new ConflictException(ErrorCode.USER_EMAIL_TAKEN);
        }

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setDisplayName(displayName);
        user.setQuotaBytes(defaultQuotaBytes);
        user.setUsedBytes(0L);
        user = userRepository.save(user);

        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = createAndSaveRefreshToken(user);

        return new TokenPair(accessToken, rawRefreshToken);
    }

    @Transactional
    public TokenPair login(String email, String rawPassowrd) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.AUTH_INVALID_CREDENTIALS));

        if (!passwordEncoder.matches(rawPassowrd, user.getPasswordHash())) {
            throw new UnauthorizedException(ErrorCode.AUTH_INVALID_CREDENTIALS);
        }

        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = createAndSaveRefreshToken(user);

        return new TokenPair(accessToken, rawRefreshToken);

    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public TokenPair refresh(String rawRefreshToken) {
        String tokenHash = hashToken(rawRefreshToken);

        RefreshToken token = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.AUTH_TOKEN_INVALID));

        if (token.getRevokedAt() != null) {
            refreshTokenRepository.revokeAllUserTokens(token.getUser());
            throw new UnauthorizedException(ErrorCode.AUTH_TOKEN_INVALID);
        }

        if (token.getExpiresAt().isBefore(Instant.now())) {
            throw new UnauthorizedException(ErrorCode.AUTH_TOKEN_INVALID);
        }

        token.setRevokedAt(Instant.now());
        refreshTokenRepository.save(token);

        User user = token.getUser();
        String newAccessToken = jwtService.generateAccessToken(user);
        String newRawRefreshToken = createAndSaveRefreshToken(user);

        return new TokenPair(newAccessToken, newRawRefreshToken);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        String tokenHash = hashToken(rawRefreshToken);

        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            token.setRevokedAt(Instant.now());
            refreshTokenRepository.save(token);
        });
    }

    private String createAndSaveRefreshToken(User user) {
        String rawToken = UUID.randomUUID().toString() + "-" + UUID.randomUUID().toString();

        String tokenHash = hashToken(rawToken);

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setTokenHash(tokenHash);
        refreshToken.setExpiresAt(Instant.now().plus(30, ChronoUnit.DAYS));

        refreshTokenRepository.save(refreshToken);

        return rawToken;
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes());

            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not found", e);
        }
    }
}
