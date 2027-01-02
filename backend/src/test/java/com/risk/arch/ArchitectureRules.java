package com.risk.arch;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 可复用的架构门禁规则定义，ARCH-01 ~ ARCH-08。
 * 主门禁扫描 com.risk；负向自测通过 root 参数将同一套规则套用到测试夹具包上。
 */
public final class ArchitectureRules {

    public static final String BASE_PACKAGE = "com.risk";

    private static final Set<String> FLOATING_TYPES = Set.of(
            double.class.getName(), float.class.getName(),
            Double.class.getName(), Float.class.getName()
    );

    private static final ArchCondition<JavaField> NO_FLOATING_POINT_FIELD =
            new ArchCondition<>("not be of floating-point type") {
                @Override
                public void check(JavaField field, ConditionEvents events) {
                    boolean floating = field.getType().getAllInvolvedRawTypes().stream()
                            .map(JavaClass::getName)
                            .anyMatch(FLOATING_TYPES::contains);
                    if (floating) {
                        events.add(SimpleConditionEvent.violated(field, String.format(
                                "Field %s.%s uses forbidden floating-point type %s",
                                field.getOwner().getName(), field.getName(), field.getType().getName())));
                    }
                }
            };

    private static final ArchCondition<JavaClass> NO_MAP_RETURN_FROM_PUBLIC_METHODS =
            new ArchCondition<>("not return java.util.Map from public methods") {
                @Override
                public void check(JavaClass clazz, ConditionEvents events) {
                    for (JavaMethod method : clazz.getMethods()) {
                        if (!method.getModifiers().contains(JavaModifier.PUBLIC)) {
                            continue;
                        }
                        JavaType returnType = method.getReturnType();
                        if (containsMap(returnType)) {
                            events.add(SimpleConditionEvent.violated(method, String.format(
                                    "Method %s.%s returns forbidden java.util.Map type: %s",
                                    clazz.getName(), method.getName(), returnType.getName())));
                        }
                    }
                }
            };

    public static final ArchRule ARCH_01_LAYER_DIRECTION = arch01(BASE_PACKAGE);
    public static final ArchRule ARCH_02_SLICE_ISOLATION = arch02(BASE_PACKAGE);
    public static final ArchRule ARCH_03_DATASOURCE_ISOLATION = arch03(BASE_PACKAGE);
    public static final ArchRule ARCH_04_TYPED_CONTRACT = arch04(BASE_PACKAGE);
    public static final ArchRule ARCH_05_PORTFOLIO_ACCESS_POLICY = arch05(BASE_PACKAGE);
    public static final ArchRule ARCH_08_JDBC_TEMPLATE_WHITELIST = arch08(BASE_PACKAGE);

    public static final List<ArchRule> ALL = List.of(
            ARCH_01_LAYER_DIRECTION,
            ARCH_02_SLICE_ISOLATION,
            ARCH_03_DATASOURCE_ISOLATION,
            ARCH_04_TYPED_CONTRACT,
            ARCH_05_PORTFOLIO_ACCESS_POLICY,
            ARCH_08_JDBC_TEMPLATE_WHITELIST
    );

    private ArchitectureRules() {
    }

    /** ARCH-01：三层单向依赖（common 零业务依赖；platform 禁依赖 analytics）。 */
    public static ArchRule arch01(String root) {
        ArchRule commonRule = ArchRuleDefinition.noClasses()
                .that().resideInAPackage(root + ".common..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(root + ".platform..", root + ".analytics..")
                .allowEmptyShould(true);
        ArchRule platformRule = ArchRuleDefinition.noClasses()
                .that().resideInAPackage(root + ".platform..")
                .should().dependOnClassesThat()
                .resideInAPackage(root + ".analytics..")
                .allowEmptyShould(true);
        return CompositeArchRule.of(commonRule).and(platformRule).allowEmptyShould(true);
    }

    /** ARCH-02：同级业务切片零互调。 */
    public static ArchRule arch02(String root) {
        return SlicesRuleDefinition.slices()
                .matching(root + ".analytics.(*)..")
                .should().notDependOnEachOther()
                .allowEmptyShould(true);
    }

    /** ARCH-03：双数据源物理隔离（analytics 禁 mapper.mysql；platform.auth 禁 mapper.ck）。 */
    public static ArchRule arch03(String root) {
        ArchRule analyticsNoMysql = ArchRuleDefinition.noClasses()
                .that().resideInAPackage(root + ".analytics..")
                .should().dependOnClassesThat()
                .resideInAPackage("..mapper.mysql..")
                .allowEmptyShould(true);
        ArchRule authNoCk = ArchRuleDefinition.noClasses()
                .that().resideInAPackage(root + ".platform.auth..")
                .should().dependOnClassesThat()
                .resideInAPackage("..mapper.ck..")
                .allowEmptyShould(true);
        return CompositeArchRule.of(analyticsNoMysql).and(authNoCk).allowEmptyShould(true);
    }

    /** ARCH-04：金融零浮点与强类型契约（DTO 禁浮点字段；Controller 禁返回 Map）。 */
    public static ArchRule arch04(String root) {
        ArchRule noFloatingFields = ArchRuleDefinition.fields()
                .that().areDeclaredInClassesThat().resideInAPackage(root + ".analytics..dto..")
                .should(NO_FLOATING_POINT_FIELD)
                .allowEmptyShould(true);
        ArchRule noMapReturns = ArchRuleDefinition.classes()
                .that().areAnnotatedWith(RestController.class)
                .should(NO_MAP_RETURN_FROM_PUBLIC_METHODS)
                .allowEmptyShould(true);
        return CompositeArchRule.of(noFloatingFields).and(noMapReturns).allowEmptyShould(true);
    }

    /** ARCH-05：组合权限强制闭环（analytics..service.. 的 *Service 必须依赖 PortfolioAccessPolicy）。 */
    public static ArchRule arch05(String root) {
        return ArchRuleDefinition.classes()
                .that().resideInAPackage(root + ".analytics..service..")
                .and().haveSimpleNameEndingWith("Service")
                .should().dependOnClassesThat()
                .haveFullyQualifiedName(root + ".platform.auth.service.PortfolioAccessPolicy")
                .allowEmptyShould(true);
    }

    /**
     * ARCH-08：JdbcTemplate 唯一白名单。
     * 除 com.risk.platform.metric.projector.CkMetricProjector 与受控动态报表执行器
     * com.risk.platform.report.exec.CkReportExecutor 外，任何类严禁依赖
     * JdbcTemplate / NamedParameterJdbcTemplate。
     */
    public static ArchRule arch08(String root) {
        String allowedProjector = root + ".platform.metric.projector.CkMetricProjector";
        String allowedReportExecutor = root + ".platform.report.exec.CkReportExecutor";
        String allowedBeanFactory = root + ".platform.config.DataSourceConfig";
        ArchRule noJdbcTemplate = ArchRuleDefinition.noClasses()
                .that().resideInAPackage(root + "..")
                .and().doNotHaveFullyQualifiedName(allowedProjector)
                .and().doNotHaveFullyQualifiedName(allowedReportExecutor)
                .and().doNotHaveFullyQualifiedName(allowedBeanFactory)
                .should().dependOnClassesThat()
                .haveFullyQualifiedName("org.springframework.jdbc.core.JdbcTemplate")
                .allowEmptyShould(true);
        ArchRule noNamedParameterJdbcTemplate = ArchRuleDefinition.noClasses()
                .that().resideInAPackage(root + "..")
                .and().doNotHaveFullyQualifiedName(allowedProjector)
                .and().doNotHaveFullyQualifiedName(allowedReportExecutor)
                .and().doNotHaveFullyQualifiedName(allowedBeanFactory)
                .should().dependOnClassesThat()
                .haveFullyQualifiedName("org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate")
                .allowEmptyShould(true);
        return CompositeArchRule.of(noJdbcTemplate)
                .and(noNamedParameterJdbcTemplate)
                .allowEmptyShould(true);
    }

    private static boolean containsMap(JavaType type) {
        if (type.toErasure().isEquivalentTo(Map.class)) {
            return true;
        }
        return type.getAllInvolvedRawTypes().stream()
                .anyMatch(rawType -> rawType.isEquivalentTo(Map.class));
    }
}
