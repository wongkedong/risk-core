package com.risk.platform.export;

import com.risk.analytics.overview.service.OverviewExportService;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.dict.dto.DictGroupDto;
import com.risk.platform.dict.dto.DictItemDto;
import com.risk.platform.dict.service.DictService;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.projector.ProjectedKey;
import com.risk.platform.metric.projector.ProjectedRow;
import com.risk.platform.metric.projector.RegisteredCkTable;
import com.risk.platform.metric.service.MetricTemplateService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Phase 4B Task 3 单元测试：UTF-8 BOM、CSV 转义/防注入、字典与数值格式化、50,000 行上限。
 */
class StreamingCsvWriterTest {

    @Test
    void writesUtf8BomAndEscapesSpecialCharacters() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (StreamingCsvWriter writer = new StreamingCsvWriter(output)) {
            writer.writeRow(List.of("列A", "列B", "列C"));
            writer.writeRow("a,b", "say \"hi\"", "line1\nline2");
        }
        byte[] bytes = output.toByteArray();
        assertEquals((byte) 0xEF, bytes[0]);
        assertEquals((byte) 0xBB, bytes[1]);
        assertEquals((byte) 0xBF, bytes[2]);
        String text = new String(bytes, StandardCharsets.UTF_8);
        assertTrue(text.startsWith("\uFEFF列A,列B,列C\r\n"));
        assertTrue(text.contains("\"a,b\",\"say \"\"hi\"\"\",\"line1\nline2\"\r\n"));
    }

    @Test
    void guardsFormulaInjectionForTextButKeepsNumericValues() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (StreamingCsvWriter writer = new StreamingCsvWriter(output)) {
            writer.writeRow("=SUM(A1:B1)", "+cmd", "-text", "@foo", "-1,234.50", "123", "+5%", "--");
        }
        String text = new String(output.toByteArray(), StandardCharsets.UTF_8)
                .substring(1);
        assertEquals("'=SUM(A1:B1),'+cmd,'-text,'@foo,\"-1,234.50\",123,+5%,--\r\n", text);
    }

    @Test
    void formatsNumbersPercentDateUnitAndDictionaryLabels() {
        DictService dictService = mock(DictService.class);
        DictItemDto buy = new DictItemDto();
        buy.setDictType("TRAN_SIDE");
        buy.setDictCode("T01");
        buy.setDictLabel("买入");
        when(dictService.listEnabledGroups())
                .thenReturn(List.of(new DictGroupDto("TRAN_SIDE", List.of(buy))));
        ExportValueFormatter formatter = new ExportValueFormatter(dictService);

        assertEquals("1,234,567.89 元", formatter.format(
                new MetricValueItem("amt", new BigDecimal("1234567.891"), null),
                def("amt", "AMOUNT", 2, "元", null)));
        assertEquals("2.5000", formatter.format(
                new MetricValueItem("nav", new BigDecimal("2.5"), null),
                def("nav", "NAV", 4, "", null)));
        assertEquals("-1,234.50", formatter.format(
                new MetricValueItem("amt", new BigDecimal("-1234.5"), null),
                def("amt", "AMOUNT", 2, "", null)));
        assertEquals("3.50%", formatter.format(
                new MetricValueItem("rate", new BigDecimal("0.035"), null),
                def("rate", "PERCENT", 2, "", null)));
        assertEquals("5.20%", formatter.format(
                new MetricValueItem("rate", new BigDecimal("5.2"), null),
                def("rate", "PERCENT_VALUE", 2, "", null)));
        assertEquals("0.12", formatter.format(
                new MetricValueItem("ratio", new BigDecimal("0.12345"), null),
                def("ratio", "RATIO", 4, "", null)));
        assertEquals("2024-02-29", formatter.format(
                new MetricValueItem("d", null, "2024-02-29 00:00:00"),
                def("d", "DATE", 2, "", null)));
        assertEquals("--", formatter.format(
                new MetricValueItem("d", null, "2024-02-30"),
                def("d", "DATE", 2, "", null)));
        assertEquals("--", formatter.format(
                new MetricValueItem("t", null, null),
                def("t", "TEXT", 2, "", null)));
        assertEquals("买入", formatter.format(
                new MetricValueItem("side", null, "T01"),
                def("side", "TEXT", 2, "", "TRAN_SIDE")));
        assertEquals("T99", formatter.format(
                new MetricValueItem("side", null, "T99"),
                def("side", "TEXT", 2, "", "TRAN_SIDE")));
        assertEquals("--", formatter.format(null, def("amt", "AMOUNT", 2, "", null)));
    }

    @Test
    void enforcesFiftyThousandRowExportLimit() {
        assertEquals(50_000L, ExportGuardException.MAX_EXPORT_ROWS);
        assertDoesNotThrow(() -> ExportGuardException.requireWithinLimit(50_000L));
        BizException ex = assertThrows(BizException.class,
                () -> ExportGuardException.requireWithinLimit(50_001L));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertEquals("导出数据超过 50,000 行上限，请缩小日期或组合范围", ex.getMessage());
    }

    @AfterEach
    void tearDown() {
        RequestContext.clear();
    }

    @Test
    void overviewExportStreamsBomTranslatedDictAndReleasesPermit() throws Exception {
        LocalDate day = LocalDate.of(2026, 1, 1);
        DictService dictService = mock(DictService.class);
        DictItemDto buy = new DictItemDto();
        buy.setDictType("TRAN_SIDE");
        buy.setDictCode("T01");
        buy.setDictLabel("买入");
        when(dictService.listEnabledGroups())
                .thenReturn(List.of(new DictGroupDto("TRAN_SIDE", List.of(buy))));
        ExportValueFormatter formatter = new ExportValueFormatter(dictService);
        PortfolioAccessPolicy policy = mock(PortfolioAccessPolicy.class);
        CkMetricProjector projector = mock(CkMetricProjector.class);
        MetricTemplateService templateService = mock(MetricTemplateService.class);
        MetaService metaService = mock(MetaService.class);
        ExportConcurrencyGuard guard = new ExportConcurrencyGuard();
        MetricDefDto sideDef = overviewDef("tran_side", "交易方向", "TEXT", "TRAN_SIDE");
        MetricDefDto navDef = overviewDef("nav", "净值", "NUMBER", null);
        MetricDefDto emptyDef = overviewDef("empty_col", "空列", "TEXT", null);
        when(templateService.resolveTemplate("overview", 2L)).thenReturn(new ResolvedTemplate(
                2L, "总览模板", List.of(sideDef, navDef, emptyDef), List.of(), List.of()));
        when(projector.countAnchor(RegisteredCkTable.DWD_VAL_SUMMARY,
                List.of("P1"), day, day)).thenReturn(1L);
        when(projector.selectAnchorKeysPage(RegisteredCkTable.DWD_VAL_SUMMARY,
                List.of("P1"), day, day, 1, ExportGuardException.BATCH_SIZE))
                .thenReturn(List.of(new ProjectedKey("P1", day)));
        when(projector.selectAnchorKeysPage(RegisteredCkTable.DWD_VAL_SUMMARY,
                List.of("P1"), day, day, 2, ExportGuardException.BATCH_SIZE))
                .thenReturn(List.of());
        when(projector.projectByDateBounds(eq(RegisteredCkTable.DWD_VAL_SUMMARY), anyList(),
                eq(List.of("P1")), eq(day), eq(day))).thenReturn(List.of(new ProjectedRow(
                        "P1", day, List.of(
                                new MetricValueItem("tran_side", null, "T01"),
                                new MetricValueItem("nav", new BigDecimal("1234.5"), null)))));
        PortfolioItemDto portfolio = new PortfolioItemDto();
        portfolio.setPortId("P1");
        portfolio.setPortName("组合一");
        when(metaService.listPortfolios(null)).thenReturn(List.of(portfolio));
        RequestContext.set(new UserPrincipal(1L, "tester", "测试员", "ADMIN", "ALL"));
        OverviewExportService service = new OverviewExportService(
                policy, projector, templateService, metaService, formatter, guard);
        MockHttpServletResponse response = new MockHttpServletResponse();

        service.export(response, List.of("P1"), day, day, 2L);

        byte[] bytes = response.getContentAsByteArray();
        assertEquals((byte) 0xEF, bytes[0]);
        assertEquals((byte) 0xBB, bytes[1]);
        assertEquals((byte) 0xBF, bytes[2]);
        String csv = new String(bytes, StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFF产品代码,产品名称,统计日期,交易方向,净值,空列\r\n"), csv);
        assertTrue(csv.contains("P1,组合一,2026-01-01,买入,\"1,234.50\",--\r\n"), csv);
        assertTrue(response.getContentType().startsWith("text/csv"));
        assertTrue(response.getHeader("Content-Disposition")
                .contains("filename*=UTF-8''overview_export.csv"));
        verify(policy).assertCanAccessAll(List.of("P1"));
    }

    @Test
    void overviewExportRejectsOverLimitBeforeStreamingAndReleasesPermit() throws Exception {
        LocalDate day = LocalDate.of(2026, 1, 1);
        PortfolioAccessPolicy policy = mock(PortfolioAccessPolicy.class);
        CkMetricProjector projector = mock(CkMetricProjector.class);
        MetricTemplateService templateService = mock(MetricTemplateService.class);
        ExportConcurrencyGuard guard = new ExportConcurrencyGuard();
        MetricDefDto navDef = overviewDef("nav", "净值", "NUMBER", null);
        when(templateService.resolveTemplate("overview", 2L)).thenReturn(new ResolvedTemplate(
                2L, "总览模板", List.of(navDef), List.of(), List.of()));
        when(projector.countAnchor(RegisteredCkTable.DWD_VAL_SUMMARY,
                List.of("P1"), day, day)).thenReturn(50_001L);
        RequestContext.set(new UserPrincipal(1L, "tester", "测试员", "ADMIN", "ALL"));
        OverviewExportService service = new OverviewExportService(
                policy, projector, templateService, mock(MetaService.class),
                mock(ExportValueFormatter.class), guard);
        MockHttpServletResponse response = new MockHttpServletResponse();

        BizException ex = assertThrows(BizException.class,
                () -> service.export(response, List.of("P1"), day, day, 2L));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertEquals("导出数据超过 50,000 行上限，请缩小日期或组合范围", ex.getMessage());
        assertEquals(0, response.getContentAsByteArray().length);
        verify(projector, never()).selectAnchorKeysPage(any(), anyList(), any(), any(),
                anyInt(), anyInt());
        ExportConcurrencyGuard.Permit permit = guard.acquire(1L);
        permit.close();
    }

    private static MetricDefDto overviewDef(String code, String name, String formatType,
                                            String dictType) {
        return new MetricDefDto(code, name, "CAT", "CAT", "GROUP", formatType, 2, "", 0, "", 0,
                "DIRECT_COLUMN", "dwd_val_summary", "COL", "DECIMAL", "PORTFOLIO", dictType);
    }

    private static MetricDefDto def(String code, String formatType, int decimalPlaces,
                                    String unit, String dictType) {
        return new MetricDefDto(code, code, "CAT", "CAT", "GROUP", formatType, decimalPlaces,
                unit, 0, "", 0, "DIRECT_COLUMN", "dwd_trn_trade", "COL", "DECIMAL",
                "TRADE", dictType);
    }
}
