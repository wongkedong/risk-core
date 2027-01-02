package com.risk.platform.report;

import com.risk.common.BizException;
import com.risk.platform.report.dto.ReportDateMode;
import com.risk.platform.report.linter.CkSqlLinter;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CkSqlLinter 单测：白名单表、标量表达式放行与 FINAL/JOIN/SELECT * /占位符拦截。
 */
class CkSqlLinterTest {

    private static final String VALID_HOLDING_SQL = "SELECT PORT_ID, SEC_ID, FULL_MV * 100 AS MV_PCT, "
            + "replaceAll(CCY, 'CNY', '人民币') AS CCY_LABEL "
            + "FROM vw_tag_val_pt_detail "
            + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate AND _sign = 1 "
            + "ORDER BY FULL_MV DESC LIMIT 100";

    private static final String VALID_TRADE_SQL = "SELECT TRADE_ID, LONG_AMOUNT, "
            + "CASE WHEN LONG_AMOUNT > 0 THEN 1 ELSE 0 END AS FLAG "
            + "FROM dwd_trn_trade "
            + "WHERE PORT_ID IN (:portIds) AND TRAN_DATE BETWEEN :startDate AND :endDate "
            + "AND TRAN_SIDE LIKE 'T%' LIMIT 50";

    @Test
    void allowsWhitelistedTableScalarExpressionsAndAliases() {
        assertTrue(CkSqlLinter.lint(VALID_HOLDING_SQL, ReportDateMode.AS_OF_DATE).isEmpty());
        assertTrue(CkSqlLinter.lint(VALID_TRADE_SQL, ReportDateMode.DATE_RANGE).isEmpty());
        assertDoesNotThrow(() -> CkSqlLinter.assertValid(VALID_HOLDING_SQL, ReportDateMode.AS_OF_DATE));
        String countSql = "SELECT COUNT(*) AS CNT FROM dwd_trn_trade "
                + "WHERE PORT_ID IN (:portIds) AND TRAN_DATE BETWEEN :startDate AND :endDate";
        assertTrue(CkSqlLinter.lint(countSql, ReportDateMode.DATE_RANGE).isEmpty());
    }

    @Test
    void rejectsJoinWithChineseReason() {
        String sql = "SELECT a.FULL_MV AS V FROM vw_tag_val_pt_detail a "
                + "LEFT JOIN dwd_ast_info b ON a.SEC_ID = b.SEC_ID "
                + "WHERE a.PORT_ID IN (:portIds) AND a.VALID_DATE = :asOfDate";
        List<String> errors = CkSqlLinter.lint(sql, ReportDateMode.AS_OF_DATE);
        assertTrue(errors.stream().anyMatch(error -> error.contains("JOIN")));
        BizException ex = assertThrows(BizException.class,
                () -> CkSqlLinter.assertValid(sql, ReportDateMode.AS_OF_DATE));
        assertTrue(ex.getMessage().contains("JOIN"));
    }

    @Test
    void rejectsFinalAndSelectStar() {
        String finalSql = "SELECT FULL_MV AS V FROM vw_tag_val_pt_detail FINAL "
                + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate";
        assertTrue(CkSqlLinter.lint(finalSql, ReportDateMode.AS_OF_DATE)
                .stream().anyMatch(error -> error.contains("FINAL")));
        String starSql = "SELECT * FROM dwd_trn_trade WHERE PORT_ID IN (:portIds) "
                + "AND TRAN_DATE BETWEEN :startDate AND :endDate LIMIT 10";
        assertTrue(CkSqlLinter.lint(starSql, ReportDateMode.DATE_RANGE)
                .stream().anyMatch(error -> error.contains("SELECT *")));
    }

    @Test
    void rejectsUnregisteredTable() {
        String sql = "SELECT FULL_MV AS V FROM dwd_secret_table "
                + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate";
        List<String> errors = CkSqlLinter.lint(sql, ReportDateMode.AS_OF_DATE);
        assertTrue(errors.stream().anyMatch(error -> error.contains("白名单")));
        assertTrue(errors.stream().anyMatch(error -> error.contains("dwd_secret_table")));
    }

    @Test
    void rejectsMissingPlaceholdersAndWrongDateMode() {
        String noPortIds = "SELECT FULL_MV AS V FROM vw_tag_val_pt_detail "
                + "WHERE VALID_DATE = :asOfDate";
        assertTrue(CkSqlLinter.lint(noPortIds, ReportDateMode.AS_OF_DATE)
                .stream().anyMatch(error -> error.contains(":portIds")));
        assertTrue(CkSqlLinter.lint(VALID_HOLDING_SQL, ReportDateMode.DATE_RANGE)
                .stream().anyMatch(error -> error.contains(":startDate")));
        assertTrue(CkSqlLinter.lint(VALID_TRADE_SQL, ReportDateMode.AS_OF_DATE)
                .stream().anyMatch(error -> error.contains(":asOfDate")));
    }

    @Test
    void rejectsCommentsMultiStatementAndWriteKeywords() {
        String commentSql = "SELECT FULL_MV AS V FROM vw_tag_val_pt_detail -- bypass\n"
                + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate";
        assertTrue(CkSqlLinter.lint(commentSql, ReportDateMode.AS_OF_DATE)
                .stream().anyMatch(error -> error.contains("注释")));
        String multiSql = VALID_HOLDING_SQL + "; SELECT 1";
        assertTrue(CkSqlLinter.lint(multiSql, ReportDateMode.AS_OF_DATE)
                .stream().anyMatch(error -> error.contains("分号")));
        String deleteSql = "SELECT FULL_MV AS V FROM vw_tag_val_pt_detail "
                + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate; DELETE FROM x";
        assertFalse(CkSqlLinter.lint(deleteSql, ReportDateMode.AS_OF_DATE).isEmpty());
        String writeSql = "SELECT FULL_MV AS V FROM vw_tag_val_pt_detail "
                + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate AND DELETE = 1";
        assertTrue(CkSqlLinter.lint(writeSql, ReportDateMode.AS_OF_DATE)
                .stream().anyMatch(error -> error.contains("写入或 DDL")));
        String keywordInString = "SELECT FULL_MV AS V FROM vw_tag_val_pt_detail "
                + "WHERE PORT_ID IN (:portIds) AND VALID_DATE = :asOfDate "
                + "AND replaceAll(CCY, 'DELETE', 'X') <> 'JOIN'";
        assertTrue(CkSqlLinter.lint(keywordInString, ReportDateMode.AS_OF_DATE).isEmpty());
    }
}
