package com.risk.platform.auth.service;

import com.risk.common.UserPrincipal;
import com.risk.platform.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Date;

/**
 * HS256 JWT 签发与校验。
 */
@Service
public class JwtTokenService {

    private static final int MIN_KEY_BYTES = 32;
    private static final String CLAIM_UID = "uid";
    private static final String CLAIM_REAL_NAME = "realName";
    private static final String CLAIM_ROLE_CODE = "roleCode";
    private static final String CLAIM_DATA_SCOPE = "dataScope";

    private final SecretKey secretKey;
    private final long expirationMillis;

    public JwtTokenService(JwtProperties jwtProperties) {
        this.secretKey = buildSecretKey(jwtProperties.getSecret());
        long expirationMinutes = jwtProperties.getExpirationMinutes() > 0
                ? jwtProperties.getExpirationMinutes() : 120L;
        this.expirationMillis = expirationMinutes * 60_000L;
    }

    public String generateToken(UserPrincipal principal) {
        Date issuedAt = new Date();
        Date expiration = new Date(issuedAt.getTime() + expirationMillis);
        return Jwts.builder()
                .subject(principal.username())
                .claim(CLAIM_UID, principal.id())
                .claim(CLAIM_REAL_NAME, principal.realName())
                .claim(CLAIM_ROLE_CODE, principal.roleCode())
                .claim(CLAIM_DATA_SCOPE, principal.dataScope())
                .issuedAt(issuedAt)
                .expiration(expiration)
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    public UserPrincipal parseToken(String token) {
        if (token == null || token.isBlank()) {
            throw new JwtException("token 不能为空");
        }
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        String username = claims.getSubject();
        Long userId = toLong(claims.get(CLAIM_UID));
        if (username == null || username.isBlank() || userId == null) {
            throw new JwtException("token 缺少用户信息");
        }
        return new UserPrincipal(
                userId,
                username,
                claims.get(CLAIM_REAL_NAME, String.class),
                claims.get(CLAIM_ROLE_CODE, String.class),
                claims.get(CLAIM_DATA_SCOPE, String.class)
        );
    }

    public long getExpiresInSeconds() {
        return expirationMillis / 1000L;
    }

    private static SecretKey buildSecretKey(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("risk.jwt.secret 不能为空");
        }
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_KEY_BYTES) {
            keyBytes = sha256(keyBytes);
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JVM 不支持 SHA-256", ex);
        }
    }

    private static Long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            return Long.valueOf(text);
        }
        return null;
    }
}
