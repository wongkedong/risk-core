package com.risk.arch;

import com.risk.arch.fixtures.analytics.holding.HoldingSliceClass;
import com.risk.arch.fixtures.analytics.overview.OverviewSliceClass;
import com.risk.arch.fixtures.analytics.overview.controller.BadMapController;
import com.risk.arch.fixtures.analytics.overview.controller.BadNestedMapController;
import com.risk.arch.fixtures.analytics.overview.controller.GoodController;
import com.risk.arch.fixtures.analytics.overview.dto.BadFloatDto;
import com.risk.arch.fixtures.analytics.overview.dto.GoodDto;
import com.risk.arch.fixtures.analytics.overview.service.BadOverviewService;
import com.risk.arch.fixtures.analytics.overview.service.GoodOverviewService;
import com.risk.arch.fixtures.analytics.trade.TradeMysqlUser;
import com.risk.arch.fixtures.common.BadCommonDep;
import com.risk.arch.fixtures.platform.BadPlatformDep;
import com.risk.arch.fixtures.platform.PlatformMarker;
import com.risk.arch.fixtures.platform.auth.AuthUsesCk;
import com.risk.arch.fixtures.platform.auth.service.PortfolioAccessPolicy;
import com.risk.arch.fixtures.platform.config.BadJdbcTemplateUser;
import com.risk.arch.fixtures.platform.metric.projector.CkMetricProjector;
import com.risk.arch.fixtures.platform.report.exec.CkReportExecutor;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 门禁自身的负向自测：验证每条规则面对违规夹具时确实抛出 AssertionError，
 * 且面对合规夹具时不会误报。
 */
class ArchitectureGuardSelfTest {

    private static final String FIXTURE_ROOT = "com.risk.arch.fixtures";

    private static JavaClasses importFixture(Class<?>... classes) {
        return new ClassFileImporter().importClasses(classes);
    }

    @Test
    void arch01_blocksCommonDependingOnPlatform() {
        JavaClasses classes = importFixture(BadCommonDep.class, PlatformMarker.class);
        ArchRule rule = ArchitectureRules.arch01(FIXTURE_ROOT);
        AssertionError error = assertThrows(AssertionError.class, () -> rule.check(classes));
        assertContains(error, BadCommonDep.class.getName());
    }

    @Test
    void arch01_blocksPlatformDependingOnAnalytics() {
        JavaClasses classes = importFixture(BadPlatformDep.class, OverviewSliceClass.class, HoldingSliceClass.class);
        ArchRule rule = ArchitectureRules.arch01(FIXTURE_ROOT);
        AssertionError error = assertThrows(AssertionError.class, () -> rule.check(classes));
        assertContains(error, BadPlatformDep.class.getName());
    }

    @Test
    void arch01_allowsIndependentPlatformClass() {
        JavaClasses classes = importFixture(PlatformMarker.class);
        assertDoesNotThrow(() -> ArchitectureRules.arch01(FIXTURE_ROOT).check(classes));
    }

    @Test
    void arch02_blocksCrossSliceDependency() {
        JavaClasses classes = importFixture(OverviewSliceClass.class, HoldingSliceClass.class);
        assertThrows(AssertionError.class, () -> ArchitectureRules.arch02(FIXTURE_ROOT).check(classes));
    }

    @Test
    void arch03_blocksAnalyticsUsingMysqlMapper() {
        JavaClasses classes = importFixture(TradeMysqlUser.class);
        AssertionError error = assertThrows(AssertionError.class,
                () -> ArchitectureRules.arch03(FIXTURE_ROOT).check(classes));
        assertContains(error, TradeMysqlUser.class.getName());
    }

    @Test
    void arch03_blocksAuthUsingCkMapper() {
        JavaClasses classes = importFixture(AuthUsesCk.class);
        AssertionError error = assertThrows(AssertionError.class,
                () -> ArchitectureRules.arch03(FIXTURE_ROOT).check(classes));
        assertContains(error, AuthUsesCk.class.getName());
    }

    @Test
    void arch04_blocksFloatingPointDtoFields() {
        JavaClasses classes = importFixture(BadFloatDto.class);
        AssertionError error = assertThrows(AssertionError.class,
                () -> ArchitectureRules.arch04(FIXTURE_ROOT).check(classes));
        assertContains(error, BadFloatDto.class.getName());
    }

    @Test
    void arch04_allowsBigDecimalDto() {
        JavaClasses classes = importFixture(GoodDto.class);
        assertDoesNotThrow(() -> ArchitectureRules.arch04(FIXTURE_ROOT).check(classes));
    }

    @Test
    void arch04_blocksControllerReturningRawMap() {
        JavaClasses classes = importFixture(BadMapController.class);
        AssertionError error = assertThrows(AssertionError.class,
                () -> ArchitectureRules.arch04(FIXTURE_ROOT).check(classes));
        assertContains(error, BadMapController.class.getSimpleName());
    }

    @Test
    void arch04_blocksControllerReturningMapInGenericArgument() {
        JavaClasses classes = importFixture(BadNestedMapController.class);
        AssertionError error = assertThrows(AssertionError.class,
                () -> ArchitectureRules.arch04(FIXTURE_ROOT).check(classes));
        assertContains(error, BadNestedMapController.class.getSimpleName());
    }

    @Test
    void arch04_allowsStronglyTypedController() {
        JavaClasses classes = importFixture(GoodController.class);
        assertDoesNotThrow(() -> ArchitectureRules.arch04(FIXTURE_ROOT).check(classes));
    }

    @Test
    void arch05_blocksServiceWithoutPortfolioAccessPolicy() {
        JavaClasses classes = importFixture(BadOverviewService.class);
        AssertionError error = assertThrows(AssertionError.class,
                () -> ArchitectureRules.arch05(FIXTURE_ROOT).check(classes));
        assertContains(error, BadOverviewService.class.getName());
    }

    @Test
    void arch05_allowsServiceDependingOnPortfolioAccessPolicy() {
        JavaClasses classes = importFixture(GoodOverviewService.class, PortfolioAccessPolicy.class);
        assertDoesNotThrow(() -> ArchitectureRules.arch05(FIXTURE_ROOT).check(classes));
    }

    @Test
    void arch08_blocksNonWhitelistedJdbcTemplateDependency() {
        JavaClasses classes = importFixture(BadJdbcTemplateUser.class);
        AssertionError error = assertThrows(AssertionError.class,
                () -> ArchitectureRules.arch08(FIXTURE_ROOT).check(classes));
        assertContains(error, BadJdbcTemplateUser.class.getName());
    }

    @Test
    void arch08_allowsWhitelistedCkMetricProjector() {
        JavaClasses classes = importFixture(CkMetricProjector.class);
        assertDoesNotThrow(() -> ArchitectureRules.arch08(FIXTURE_ROOT).check(classes));
    }

    @Test
    void arch08_allowsWhitelistedCkReportExecutor() {
        JavaClasses classes = importFixture(CkReportExecutor.class);
        assertDoesNotThrow(() -> ArchitectureRules.arch08(FIXTURE_ROOT).check(classes));
    }

    private static void assertContains(AssertionError error, String expected) {
        String message = error.getMessage();
        if (message == null || !message.contains(expected)) {
            throw new AssertionError("Expected violation message to contain [" + expected + "] but was: " + message);
        }
    }
}
