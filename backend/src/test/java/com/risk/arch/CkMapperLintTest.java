package com.risk.arch;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CK Mapper SQL 静态门禁：扫描主目录 XML，并用负向/正向内存样本验证每条规则。
 */
class CkMapperLintTest {

    private static final Path CK_MAPPER_DIR =
            Paths.get("src", "main", "resources", "mapper", "ck");

    @Test
    void lintAllCkMappers() {
        List<CkSqlLinter.Violation> violations = CkSqlLinter.lintDirectory(CK_MAPPER_DIR);
        assertTrue(violations.isEmpty(), () -> "CK Mapper lint violations:\n"
                + violations.stream().map(CkSqlLinter.Violation::toString)
                .collect(Collectors.joining("\n")));
    }

    @Test
    void sql01a_rejectsInsertUpdateDeleteTags() {
        String xml = """
                <mapper namespace="test">
                    <insert id="i1">INSERT INTO t_a VALUES (1)</insert>
                    <update id="u1">UPDATE t_a SET x = 1</update>
                    <delete id="d1">DELETE FROM t_a WHERE id = 1</delete>
                </mapper>
                """;
        List<CkSqlLinter.Violation> violations = CkSqlLinter.lintXml("write.xml", xml);
        assertEquals(3, countRule(violations, CkSqlLinter.SQL_01A));
    }

    @Test
    void sql01b_rejectsSelectStar() {
        String xml = """
                <mapper namespace="test">
                    <select id="plainStar">SELECT * FROM t_a LIMIT 10</select>
                    <select id="qualifiedStar">SELECT a.* FROM t_a a LIMIT 10</select>
                </mapper>
                """;
        List<CkSqlLinter.Violation> violations = CkSqlLinter.lintXml("star.xml", xml);
        assertEquals(2, countRule(violations, CkSqlLinter.SQL_01B));
    }

    @Test
    void sql01c_rejectsFinal() {
        String xml = """
                <mapper namespace="test">
                    <select id="finalQuery">SELECT id FROM t_a FINAL WHERE id = 1</select>
                </mapper>
                """;
        List<CkSqlLinter.Violation> violations = CkSqlLinter.lintXml("final.xml", xml);
        assertEquals(1, countRule(violations, CkSqlLinter.SQL_01C));
    }

    @Test
    void sql02_rejectsJoinWithoutWhitelist() {
        String xml = """
                <mapper namespace="test">
                    <select id="joinQuery">SELECT a.id FROM t_a a JOIN t_b b ON a.id = b.id</select>
                </mapper>
                """;
        List<CkSqlLinter.Violation> violations = CkSqlLinter.lintXml("join.xml", xml);
        assertEquals(1, countRule(violations, CkSqlLinter.SQL_02));
    }

    @Test
    void sql02_allowsJoinWithWhitelistCommentAbove() {
        String xml = """
                <mapper namespace="test">
                    <!-- @allow-ck-join: test -->
                    <select id="joinQuery">SELECT a.id FROM t_a a JOIN t_b b ON a.id = b.id</select>
                </mapper>
                """;
        List<CkSqlLinter.Violation> violations = CkSqlLinter.lintXml("join-allowed.xml", xml);
        assertTrue(violations.isEmpty(), () -> "Expected whitelist to allow JOIN, got: " + violations);
    }

    @Test
    void sql02_allowsJoinWithWhitelistCommentInside() {
        String xml = """
                <mapper namespace="test">
                    <select id="joinQuery">
                        <!-- @allow-ck-join: small dimension table -->
                        SELECT a.id FROM t_a a JOIN t_b b ON a.id = b.id
                    </select>
                </mapper>
                """;
        List<CkSqlLinter.Violation> violations = CkSqlLinter.lintXml("join-inside.xml", xml);
        assertTrue(violations.isEmpty(), () -> "Expected in-node whitelist to allow JOIN, got: " + violations);
    }

    @Test
    void sql03_requiresLimitForDwdTrnTradeDetailQuery() {
        String missingLimit = """
                <mapper namespace="test">
                    <select id="tradeDetail">SELECT id FROM dwd_trn_trade WHERE id = 1</select>
                </mapper>
                """;
        List<CkSqlLinter.Violation> missing = CkSqlLinter.lintXml("trade-no-limit.xml", missingLimit);
        assertEquals(1, countRule(missing, CkSqlLinter.SQL_03));

        String withLimit = """
                <mapper namespace="test">
                    <select id="tradeDetail">SELECT id FROM dwd_trn_trade WHERE id = 1 LIMIT 100</select>
                </mapper>
                """;
        assertTrue(CkSqlLinter.lintXml("trade-limit.xml", withLimit).isEmpty());

        String countOnly = """
                <mapper namespace="test">
                    <select id="tradeCount">SELECT COUNT(*) FROM dwd_trn_trade WHERE id = 1</select>
                </mapper>
                """;
        assertTrue(CkSqlLinter.lintXml("trade-count.xml", countOnly).isEmpty());
    }

    @Test
    void combinedBadSample_reportsAllRules() {
        String xml = """
                <mapper namespace="test">
                    <select id="bad">SELECT * FROM dwd_trn_trade a FINAL JOIN t_b b ON a.id = b.id</select>
                </mapper>
                """;
        List<CkSqlLinter.Violation> violations = CkSqlLinter.lintXml("bad.xml", xml);
        Set<String> rules = violations.stream()
                .map(CkSqlLinter.Violation::rule)
                .collect(Collectors.toSet());
        assertTrue(rules.contains(CkSqlLinter.SQL_01B), () -> "Missing SQL-01b in " + rules);
        assertTrue(rules.contains(CkSqlLinter.SQL_01C), () -> "Missing SQL-01c in " + rules);
        assertTrue(rules.contains(CkSqlLinter.SQL_02), () -> "Missing SQL-02 in " + rules);
        assertTrue(rules.contains(CkSqlLinter.SQL_03), () -> "Missing SQL-03 in " + rules);
        assertFalse(rules.contains(CkSqlLinter.SQL_01A));
    }

    @Test
    void parsesMybatisDoctypeOffline() {
        String xml = """
                <!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN"
                        "http://mybatis.org/dtd/mybatis-3-mapper.dtd">
                <mapper namespace="test">
                    <select id="clean">SELECT id FROM t_a WHERE id = #{id} LIMIT 1</select>
                </mapper>
                """;
        List<CkSqlLinter.Violation> violations = CkSqlLinter.lintXml("clean.xml", xml);
        assertTrue(violations.isEmpty(), () -> "Expected clean mapper XML to pass, got: " + violations);
    }

    private static long countRule(List<CkSqlLinter.Violation> violations, String rule) {
        return violations.stream().filter(v -> v.rule().equals(rule)).count();
    }
}
