package com.risk.platform.config;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Profile;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T4D-1-1：prod 强密钥启动门禁单测（空值 / 弱密钥 / 开发默认值阻断，合法强密钥放行）。
 */
class ProdSecurityStartupValidatorTest {

    private static final String STRONG_SECRET =
            "prod-7f3a9c2e41b8d6f0a5c9e2b7d4f1a8c3e6b9d2f5";

    @Test
    void rejectsNullAndBlankSecret() {
        assertThrows(IllegalStateException.class,
                () -> new ProdSecurityStartupValidator(null).afterPropertiesSet());
        assertThrows(IllegalStateException.class,
                () -> new ProdSecurityStartupValidator("   ").afterPropertiesSet());
    }

    @Test
    void rejectsShortWeakSecret() {
        assertThrows(IllegalStateException.class,
                () -> new ProdSecurityStartupValidator("short-secret-16").afterPropertiesSet());
    }

    @Test
    void rejectsKnownDevelopmentDefaultSecret() {
        assertThrows(IllegalStateException.class,
                () -> new ProdSecurityStartupValidator("risk-mvp-local-jwt-secret-key-change-me-2026")
                        .afterPropertiesSet());
    }

    @Test
    void allowsStrongSecretWithAtLeast32Chars() {
        assertDoesNotThrow(
                () -> new ProdSecurityStartupValidator(STRONG_SECRET).afterPropertiesSet());
    }

    @Test
    void validatorOnlyActivatesUnderProdProfile() {
        Profile profile = ProdSecurityStartupValidator.class.getAnnotation(Profile.class);
        assertTrue(profile != null, "必须声明 @Profile");
        assertFalse(profile.value().length == 0);
        assertTrue(profile.value()[0].equals("prod"));
    }
}
