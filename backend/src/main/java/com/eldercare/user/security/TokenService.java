package com.eldercare.user.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eldercare.common.BizException;
import com.eldercare.common.TimeUtil;
import com.eldercare.user.entity.UserAccount;
import com.eldercare.user.entity.UserAuthToken;
import com.eldercare.user.enums.AccountStatus;
import com.eldercare.user.enums.Role;
import com.eldercare.user.mapper.UserAccountMapper;
import com.eldercare.user.mapper.UserAuthTokenMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.stereotype.Service;

@Service
public class TokenService {
    public static final Duration ACCESS_TOKEN_TTL = Duration.ofHours(2);
    public static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(7);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserAuthTokenMapper tokenMapper;
    private final UserAccountMapper accountMapper;

    public TokenService(UserAuthTokenMapper tokenMapper, UserAccountMapper accountMapper) {
        this.tokenMapper = tokenMapper;
        this.accountMapper = accountMapper;
    }

    public record TokenPair(String accessToken, String refreshToken, long expiresIn) {
    }

    public record Rotation(String accessToken, String refreshToken, long expiresIn, Long userId) {
    }

    public TokenPair issue(Long userId) {
        String access = randomToken();
        String refresh = randomToken();
        LocalDateTime now = TimeUtil.now();
        UserAuthToken token = new UserAuthToken();
        token.setUserId(userId);
        token.setAccessTokenHash(sha256(access));
        token.setAccessExpiresAt(now.plus(ACCESS_TOKEN_TTL));
        token.setRefreshTokenHash(sha256(refresh));
        token.setRefreshExpiresAt(now.plus(REFRESH_TOKEN_TTL));
        token.setCreatedAt(now);
        token.setUpdatedAt(now);
        tokenMapper.insert(token);
        return new TokenPair(access, refresh, ACCESS_TOKEN_TTL.toSeconds());
    }

    public CurrentUser resolveAccess(String token) {
        if (token == null || token.isBlank()) {
            throw BizException.unauthorized("请先登录");
        }
        UserAuthToken row = tokenMapper.selectOne(new LambdaQueryWrapper<UserAuthToken>()
                .eq(UserAuthToken::getAccessTokenHash, sha256(token)));
        if (row == null || row.getAccessExpiresAt().isBefore(TimeUtil.now())) {
            if (row != null) {
                tokenMapper.deleteById(row.getId());
            }
            throw BizException.unauthorized("登录已失效，请重新登录");
        }
        UserAccount account = accountMapper.selectById(row.getUserId());
        if (account == null || !AccountStatus.ENABLED.name().equals(account.getStatus())) {
            throw BizException.unauthorized("账号已禁用或不存在");
        }
        return toCurrentUser(account);
    }

    public Rotation rotateRefresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw BizException.unauthorized("刷新令牌无效");
        }
        UserAuthToken row = tokenMapper.selectOne(new LambdaQueryWrapper<UserAuthToken>()
                .eq(UserAuthToken::getRefreshTokenHash, sha256(refreshToken)));
        if (row == null || row.getRefreshExpiresAt().isBefore(TimeUtil.now())) {
            if (row != null) {
                tokenMapper.deleteById(row.getId());
            }
            throw BizException.unauthorized("刷新令牌已失效，请重新登录");
        }
        UserAccount account = accountMapper.selectById(row.getUserId());
        if (account == null || !AccountStatus.ENABLED.name().equals(account.getStatus())) {
            tokenMapper.deleteById(row.getId());
            throw BizException.unauthorized("账号已禁用或不存在");
        }
        String access = randomToken();
        String refresh = randomToken();
        LocalDateTime now = TimeUtil.now();
        int rotated = tokenMapper.update(null, new LambdaUpdateWrapper<UserAuthToken>()
                .eq(UserAuthToken::getId, row.getId())
                .eq(UserAuthToken::getRefreshTokenHash, sha256(refreshToken))
                .set(UserAuthToken::getAccessTokenHash, sha256(access))
                .set(UserAuthToken::getAccessExpiresAt, now.plus(ACCESS_TOKEN_TTL))
                .set(UserAuthToken::getRefreshTokenHash, sha256(refresh))
                .set(UserAuthToken::getRefreshExpiresAt, now.plus(REFRESH_TOKEN_TTL))
                .set(UserAuthToken::getUpdatedAt, now));
        if (rotated != 1) throw BizException.unauthorized("刷新令牌已失效，请重新登录");
        return new Rotation(access, refresh, ACCESS_TOKEN_TTL.toSeconds(), row.getUserId());
    }

    public void revokeCurrent(String accessToken) {
        if (accessToken != null && !accessToken.isBlank()) {
            tokenMapper.delete(new LambdaQueryWrapper<UserAuthToken>()
                    .eq(UserAuthToken::getAccessTokenHash, sha256(accessToken)));
        }
    }

    public void revokeAll(Long userId) {
        tokenMapper.delete(new LambdaQueryWrapper<UserAuthToken>().eq(UserAuthToken::getUserId, userId));
    }

    public CurrentUser toCurrentUser(UserAccount account) {
        return new CurrentUser(account.getId(), account.getUsername(), account.getRealName(),
                Role.valueOf(account.getRole()), Boolean.TRUE.equals(account.getMustChangePassword()));
    }

    public static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("摘要计算失败", ex);
        }
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
