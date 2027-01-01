package com.risk.arch;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/**
 * 主架构门禁：只扫描 src/main/java 中的主代码类，逐条执行 ARCH-01 ~ ARCH-05、ARCH-08。
 */
class ArchitectureGuardTest {

    private static final JavaClasses MAIN_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(ArchitectureRules.BASE_PACKAGE);

    @Test
    void arch01_layerDirection() {
        ArchitectureRules.ARCH_01_LAYER_DIRECTION.check(MAIN_CLASSES);
    }

    @Test
    void arch02_sliceIsolation() {
        ArchitectureRules.ARCH_02_SLICE_ISOLATION.check(MAIN_CLASSES);
    }

    @Test
    void arch03_datasourceIsolation() {
        ArchitectureRules.ARCH_03_DATASOURCE_ISOLATION.check(MAIN_CLASSES);
    }

    @Test
    void arch04_typedContract() {
        ArchitectureRules.ARCH_04_TYPED_CONTRACT.check(MAIN_CLASSES);
    }

    @Test
    void arch05_portfolioAccessPolicy() {
        ArchitectureRules.ARCH_05_PORTFOLIO_ACCESS_POLICY.check(MAIN_CLASSES);
    }

    @Test
    void arch08_jdbcTemplateWhitelist() {
        ArchitectureRules.ARCH_08_JDBC_TEMPLATE_WHITELIST.check(MAIN_CLASSES);
    }
}
