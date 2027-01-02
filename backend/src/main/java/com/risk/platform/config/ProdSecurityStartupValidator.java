package com.risk.platform.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * 生产 Profile 启动门禁：校验 app.jwt.secret 必须为足够强度的外部密钥，
 * 缺失、过短或命中已知开发默认值时直接中断启动。
 */
@Component
@Profile("prod")
public class ProdSecurityStartupValidator implements InitializingBean {

    static final int MIN_SECRET_LENGTH = 32;

    private static final List<String> KNOWN_DEV_SECRETS = List.of(
            "risk-mvp-local-jwt-secret-key-change-me-2026",
            "risk-mvp-local-jwt-secret",
            "change-me",
            "changeme",
            "dev-secret",
            "risk-mvp-jwt-secret"
    );

    private final String jwtSecret;

    public ProdSecurityStartupValidator(@Value("${app.jwt.secret:}") String jwtSecret) {
        this.jwtSecret = jwtSecret;
    }

    @Override
    public void afterPropertiesSet() {
        validate(jwtSecret);
    }

    static void validate(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "生产环境 app.jwt.secret 不能为空，请通过环境变量 APP_JWT_SECRET 注入强密钥");
        }
        String trimmed = secret.trim();
        if (trimmed.length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException(
                    "生产环境 app.jwt.secret 长度必须不少于 " + MIN_SECRET_LENGTH + " 个字符");
        }
        if (KNOWN_DEV_SECRETS.contains(trimmed.toLowerCase(Locale.ROOT))) {
            throw new IllegalStateException(
                    "生产环境 app.jwt.secret 不允许使用开发默认密钥");
        }
    }
}
