package com.risk.analytics;

import com.risk.analytics.holding.controller.HoldingController;
import com.risk.analytics.holding.dto.FullAssetMetricRow;
import com.risk.analytics.holding.dto.HoldingAllocationDto;
import com.risk.analytics.holding.dto.HoldingDetailRowDto;
import com.risk.analytics.holding.dto.HoldingItemDto;
import com.risk.analytics.holding.dto.HoldingNetAssetDto;
import com.risk.analytics.holding.dto.PenetrationMode;
import com.risk.analytics.holding.mapper.ck.HoldingCkMapper;
import com.risk.analytics.holding.service.HoldingChangeService;
import com.risk.analytics.holding.service.HoldingExportService;
import com.risk.analytics.holding.service.HoldingService;
import com.risk.analytics.trade.controller.TradeController;
import com.risk.analytics.trade.dto.TradeMetricRow;
import com.risk.analytics.trade.mapper.ck.TradeCkMapper;
import com.risk.analytics.trade.service.TradeExportService;
import com.risk.analytics.trade.service.TradeService;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.PageResult;
import com.risk.platform.auth.service.PortfolioAccessPolicy;
import com.risk.platform.config.GlobalExceptionHandler;
import com.risk.platform.meta.dto.PortfolioItemDto;
import com.risk.platform.meta.service.MetaService;
import com.risk.platform.metric.dto.MetricDefDto;
import com.risk.platform.metric.dto.MetricValueItem;
import com.risk.platform.metric.dto.ResolvedTemplate;
import com.risk.platform.metric.projector.AssetZipperRow;
import com.risk.platform.metric.projector.CkMetricProjector;
import com.risk.platform.metric.projector.HoldingProjectedRow;
import com.risk.platform.metric.projector.TradeProjectedRow;
import com.risk.platform.metric.projector.TradeProjectionQuery;
import com.risk.platform.metric.service.MetricTemplateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * holding（资产配置 / 全量资产）与 trade 垂直切片单测（全离线）。
 */
class HoldingTradeSlicesTest {

    private static final LocalDate D = LocalDate.of(2026, 1, 15);
    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate END = LocalDate.of(2026, 1, 31);

    private PortfolioAccessPolicy accessPolicy;
    private HoldingCkMapper holdingMapper;
    private CkMetricProjector projector;
    private MetricTemplateService metricTemplateService;
    private MetaService metaService;
    private TradeCkMapper tradeMapper;
    private HoldingService holdingService;
    private TradeService tradeService;

    @BeforeEach
    void setUp() {
        accessPolicy = mock(PortfolioAccessPolicy.class);
        holdingMapper = mock(HoldingCkMapper.class);
        projector = mock(CkMetricProjector.class);
        metricTemplateService = mock(MetricTemplateService.class);
        metaService = mock(MetaService.class);
        tradeMapper = mock(TradeCkMapper.class);
        holdingService = new HoldingService(holdingMapper, projector, accessPolicy,
                metricTemplateService, metaService);
        tradeService = new TradeService(tradeMapper, accessPolicy, projector,
                metricTemplateService, metaService);
        when(metaService.listPortfolios(null)).thenReturn(List.of(
                portfolio("P1", "稳健一号"), portfolio("P2", "成长二号")));
    }

    @Test
    void holdingPermissionGuardRunsBeforeAnyQuery() {
        doThrow(new BizException(ErrorCode.FORBIDDEN, "无权访问目标组合"))
                .when(accessPolicy).assertCanAccessAll(List.of("P-DENIED"));

        assertError(ErrorCode.FORBIDDEN,
                () -> holdingService.getAllocation(List.of("P-DENIED"), D, "DIRECT", "SEC_TYPE"));
        assertError(ErrorCode.FORBIDDEN,
                () -> holdingService.getAllocationDetails(List.of("P-DENIED"), D,
                        "DIRECT", "SEC_TYPE", null, 1, 20));
        assertError(ErrorCode.FORBIDDEN,
                () -> holdingService.getFullAssets(List.of("P-DENIED"), START, END,
                        "DIRECT", 1L, 1, 20));
        verifyNoInteractions(holdingMapper, projector, metricTemplateService, metaService);
    }

    @Test
    void holdingAllocationGroupsByHoldingColumnWithoutAssetQuery() {
        when(holdingMapper.findHoldings(List.of("P1", "P2"), D, PenetrationMode.DIRECT.penetrateTypes()))
                .thenReturn(List.of(
                        holding("P1", "S1", "交易性", new BigDecimal("60")),
                        holding("P2", "S2", "  ", new BigDecimal("40"))));

        HoldingAllocationDto dto = holdingService.getAllocation(
                List.of("P1", "P2"), D, "DIRECT", "ACCOUNT_CLASS_TYPE");

        assertEquals(new BigDecimal("100"), dto.totalFullMv());
        assertEquals("DIRECT", dto.penetrationMode());
        assertEquals("ACCOUNT_CLASS_TYPE", dto.dimension());
        assertEquals(2, dto.slices().size());
        assertEquals("交易性", dto.slices().get(0).category());
        assertEquals(new BigDecimal("0.600000"), dto.slices().get(0).mvRatio());
        assertEquals("未分类", dto.slices().get(1).category());
        assertEquals(new BigDecimal("0.400000"), dto.slices().get(1).mvRatio());
        verifyNoInteractions(projector);
    }

    @Test
    void holdingAllocationResolvesAssetDimensionByZipper() {
        when(holdingMapper.findHoldings(List.of("P1"), D, PenetrationMode.SELF_ONLY.penetrateTypes()))
                .thenReturn(List.of(holding("P1", "S1", "交易性", new BigDecimal("100"))));
        when(projector.projectAssetZipper(anyList(), eq(List.of("S1")), eq(D), eq(D)))
                .thenReturn(List.of(new AssetZipperRow("S1", D.minusDays(5), D.plusDays(5),
                        List.of(new MetricValueItem("SEC_TYPE", null, "利率债")))));

        HoldingAllocationDto dto = holdingService.getAllocation(
                List.of("P1"), D, "SELF_ONLY", "SEC_TYPE");

        assertEquals(1, dto.slices().size());
        assertEquals("利率债", dto.slices().get(0).category());
        assertEquals(new BigDecimal("1.000000"), dto.slices().get(0).mvRatio());
        verify(projector).projectAssetZipper(anyList(), eq(List.of("S1")), eq(D), eq(D));
    }

    @Test
    void holdingAllocationDetailsFilterCategoryAndComputeRatios() {
        when(holdingMapper.findHoldings(List.of("P1"), D, PenetrationMode.DIRECT.penetrateTypes()))
                .thenReturn(List.of(
                        holding("P1", "S1", "交易性", new BigDecimal("100")),
                        holding("P1", "S2", "债权投资", new BigDecimal("300"))));
        when(holdingMapper.findNetAssets(List.of("P1"), D))
                .thenReturn(List.of(netAsset("P1", new BigDecimal("1000"))));

        PageResult<HoldingDetailRowDto> page = holdingService.getAllocationDetails(
                List.of("P1"), D, "DIRECT", "ACCOUNT_CLASS_TYPE", "交易性", 1, 10);

        assertEquals(1L, page.getTotal());
        HoldingDetailRowDto row = page.getItems().get(0);
        assertEquals("P1", row.portId());
        assertEquals("稳健一号", row.portName());
        assertEquals("S1", row.secId());
        assertEquals("交易性", row.category());
        assertEquals(new BigDecimal("0.250000"), row.mvRatio());
        assertEquals(new BigDecimal("0.100000"), row.navRatio());
    }

    @Test
    void holdingAllocationDetailsReturnsNullNavRatioWhenNetAssetMissing() {
        when(holdingMapper.findHoldings(List.of("P1"), D, PenetrationMode.DIRECT.penetrateTypes()))
                .thenReturn(List.of(holding("P1", "S1", "交易性", new BigDecimal("100"))));
        when(holdingMapper.findNetAssets(List.of("P1"), D)).thenReturn(List.of());

        PageResult<HoldingDetailRowDto> page = holdingService.getAllocationDetails(
                List.of("P1"), D, "DIRECT", "ACCOUNT_CLASS_TYPE", null, 1, 10);

        assertEquals(1L, page.getTotal());
        assertNull(page.getItems().get(0).navRatio());
        assertEquals(new BigDecimal("1.000000"), page.getItems().get(0).mvRatio());
    }

    @Test
    void holdingFullAssetsHoldingOnlyTemplateNeverQueriesAssetZipper() {
        MetricDefDto fullMv = def("full_mv", "vw_tag_val_pt_detail", "FULL_MV", "DECIMAL", "HOLDING");
        when(metricTemplateService.resolveTemplate("holding", 10L))
                .thenReturn(tpl(10L, List.of(fullMv)));
        when(projector.countHoldingRows(List.of("P1"), PenetrationMode.DIRECT.penetrateTypes(), START, END))
                .thenReturn(1L);
        when(projector.projectHoldingPage(List.of(fullMv), List.of("P1"),
                PenetrationMode.DIRECT.penetrateTypes(), START, END, 1, 20))
                .thenReturn(List.of(new HoldingProjectedRow("P1", D, "S1", "国债", "计划A",
                        "交易性", "00", List.of(new MetricValueItem("full_mv", new BigDecimal("500"), null)))));

        PageResult<FullAssetMetricRow> page = holdingService.getFullAssets(
                List.of("P1"), START, END, "DIRECT", 10L, 1, 20);

        assertEquals(1L, page.getTotal());
        FullAssetMetricRow row = page.getItems().get(0);
        assertEquals("稳健一号", row.portName());
        assertEquals("S1", row.secId());
        assertEquals(1, row.items().size());
        assertEquals(new BigDecimal("500"), row.items().get(0).numericValue());
        verify(projector, never()).projectAssetZipper(anyList(), anyList(), any(LocalDate.class),
                any(LocalDate.class));
    }

    @Test
    void holdingFullAssetsMergesAssetZipperByDay() {
        MetricDefDto fullMv = def("full_mv", "vw_tag_val_pt_detail", "FULL_MV", "DECIMAL", "HOLDING");
        MetricDefDto secType = def("sec_type", "dwd_ast_info", "SEC_TYPE", "TEXT", "ASSET");
        when(metricTemplateService.resolveTemplate("holding", 11L))
                .thenReturn(tpl(11L, List.of(fullMv, secType)));
        LocalDate nextDay = D.plusDays(1);
        when(projector.countHoldingRows(List.of("P1"), PenetrationMode.DIRECT.penetrateTypes(), START, END))
                .thenReturn(2L);
        when(projector.projectHoldingPage(List.of(fullMv), List.of("P1"),
                PenetrationMode.DIRECT.penetrateTypes(), START, END, 1, 20))
                .thenReturn(List.of(
                        new HoldingProjectedRow("P1", D, "S1", "国债", "计划A", "交易性", "00",
                                List.of(new MetricValueItem("full_mv", new BigDecimal("500"), null))),
                        new HoldingProjectedRow("P1", nextDay, "S1", "国债", "计划A", "交易性", "00",
                                List.of(new MetricValueItem("full_mv", new BigDecimal("600"), null)))));
        when(projector.projectAssetZipper(List.of(secType), List.of("S1"), D, nextDay))
                .thenReturn(List.of(
                        new AssetZipperRow("S1", D, D,
                                List.of(new MetricValueItem("sec_type", null, "债券"))),
                        new AssetZipperRow("S1", nextDay, END,
                                List.of(new MetricValueItem("sec_type", null, "基金")))));

        PageResult<FullAssetMetricRow> page = holdingService.getFullAssets(
                List.of("P1"), START, END, "DIRECT", 11L, 1, 20);

        assertEquals(2L, page.getTotal());
        assertEquals("债券", page.getItems().get(0).items().get(1).textValue());
        assertEquals("基金", page.getItems().get(1).items().get(1).textValue());
        assertEquals("sec_type", page.getItems().get(1).items().get(1).metricCode());
    }

    @Test
    void holdingFullAssetsRejectsOversizedRangeAndInvalidPaging() {
        LocalDate tooFar = LocalDate.of(2027, 1, 3);
        assertError(ErrorCode.BAD_REQUEST,
                () -> holdingService.getFullAssets(List.of("P1"), START, tooFar,
                        "DIRECT", null, 1, 20));
        assertError(ErrorCode.BAD_REQUEST,
                () -> holdingService.getFullAssets(List.of("P1"), END, START,
                        "DIRECT", null, 1, 20));
        assertError(ErrorCode.BAD_REQUEST,
                () -> holdingService.getFullAssets(List.of("P1"), START, END,
                        "DIRECT", null, 0, 20));
        assertError(ErrorCode.BAD_REQUEST,
                () -> holdingService.getFullAssets(List.of("P1"), START, END,
                        "DIRECT", null, 1, 201));
        assertError(ErrorCode.BAD_REQUEST,
                () -> holdingService.getAllocationDetails(List.of("P1"), D,
                        "DIRECT", "SEC_TYPE", null, 1, 201));
        verifyNoInteractions(holdingMapper, projector, metricTemplateService);
    }

    @Test
    void tradeRecordsRejectsOversizedRangeAndInvalidPaging() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate endTooFar = LocalDate.of(2027, 1, 3);
        LocalDate endExact = LocalDate.of(2027, 1, 2);

        assertBadRequest(() -> tradeService.getTradeRecords(List.of("P1"), start, endTooFar, null,
                List.of(), null, null, false, 1, 50));
        assertBadRequest(() -> tradeService.getTradeRecords(List.of("P1"), endExact, start, null,
                List.of(), null, null, false, 1, 50));
        assertBadRequest(() -> tradeService.getTradeRecords(List.of("P1"), start, endExact, null,
                List.of(), null, null, false, 0, 50));
        assertBadRequest(() -> tradeService.getTradeRecords(List.of("P1"), start, endExact, null,
                List.of(), null, null, false, 1, 0));
        assertBadRequest(() -> tradeService.getTradeRecords(List.of("P1"), start, endExact, null,
                List.of(), null, null, false, 1, 201));
        verifyNoInteractions(tradeMapper, projector, metricTemplateService);
    }

    @Test
    void tradeRecordsReturnsTemplateRowsWithPortAndSecNames() {
        MetricDefDto longAmount = def("long_amount", "dwd_trn_trade", "LONG_AMOUNT", "DECIMAL", "TRADE");
        when(metricTemplateService.resolveTemplate("trade", 10L))
                .thenReturn(tpl(10L, List.of(longAmount)));
        TradeProjectionQuery query = new TradeProjectionQuery(List.of("P1"), START, END,
                List.of(), List.of(), null, false);
        when(projector.countTradeRows(query)).thenReturn(2L);
        when(projector.projectTradePage(query, List.of(longAmount), 2, 50))
                .thenReturn(List.of(new TradeProjectedRow("T1", "P1", D, "S1",
                        List.of(new MetricValueItem("long_amount", new BigDecimal("500"), null)))));
        when(projector.projectAssetZipper(anyList(), eq(List.of("S1")), eq(START), eq(END)))
                .thenReturn(List.of(new AssetZipperRow("S1", START, END,
                        List.of(new MetricValueItem("sec_name", null, "国债A")))));

        PageResult<TradeMetricRow> result = tradeService.getTradeRecords(List.of("P1"), START, END,
                10L, List.of(), null, null, false, 2, 50);

        assertEquals(2L, result.getTotal());
        assertEquals(2, result.getPage());
        assertEquals(50, result.getSize());
        TradeMetricRow row = result.getItems().get(0);
        assertEquals("T1", row.tradeId());
        assertEquals("稳健一号", row.portName());
        assertEquals("国债A", row.secName());
        assertEquals(new BigDecimal("500"), row.items().get(0).numericValue());
        verify(accessPolicy).assertCanAccessAll(List.of("P1"));
    }

    @Test
    void tradeRecordsEmptyCountReturnsEmptyPage() {
        MetricDefDto longAmount = def("long_amount", "dwd_trn_trade", "LONG_AMOUNT", "DECIMAL", "TRADE");
        when(metricTemplateService.resolveTemplate("trade", null))
                .thenReturn(tpl(null, List.of(longAmount)));
        TradeProjectionQuery query = new TradeProjectionQuery(List.of("P1"), START, END,
                List.of(), List.of(), null, false);
        when(projector.countTradeRows(query)).thenReturn(0L);

        PageResult<TradeMetricRow> result = tradeService.getTradeRecords(List.of("P1"), START, END,
                null, List.of(), null, null, false, 1, 20);

        assertTrue(result.getItems().isEmpty());
        assertEquals(0L, result.getTotal());
        verify(projector, never()).projectTradePage(any(), any(), anyInt(), anyInt());
    }

    @Test
    void controllersExposeHoldingAllocationAndTradeRoutes() throws Exception {
        MetricDefDto longAmount = def("long_amount", "dwd_trn_trade", "LONG_AMOUNT", "DECIMAL", "TRADE");
        when(holdingMapper.findHoldings(List.of("P1"), D, PenetrationMode.DIRECT.penetrateTypes()))
                .thenReturn(List.of(holding("P1", "S1", "交易性", new BigDecimal("100"))));
        when(holdingMapper.findNetAssets(List.of("P1"), D)).thenReturn(List.of());
        when(metricTemplateService.resolveTemplate("trade", 10L))
                .thenReturn(tpl(10L, List.of(longAmount)));
        when(projector.countTradeRows(any())).thenReturn(1L);
        when(projector.projectTradePage(any(), anyList(), eq(1), eq(20)))
                .thenReturn(List.of(new TradeProjectedRow("T1", "P1", D, "S1",
                        List.of(new MetricValueItem("long_amount", new BigDecimal("500"), null)))));

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                        new HoldingController(holdingService, mock(HoldingChangeService.class),
                                mock(HoldingExportService.class)),
                        new TradeController(tradeService, mock(TradeExportService.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mockMvc.perform(get("/api/analytics/holding/allocation")
                        .param("portIds", "P1").param("bizDate", "2026-01-15")
                        .param("penetrationMode", "DIRECT").param("dimension", "ACCOUNT_CLASS_TYPE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalFullMv").value(100))
                .andExpect(jsonPath("$.data.slices[0].category").value("交易性"));
        mockMvc.perform(get("/api/analytics/holding/allocation/details")
                        .param("portIds", "P1").param("bizDate", "2026-01-15")
                        .param("dimension", "ACCOUNT_CLASS_TYPE").param("category", "交易性"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].secId").value("S1"))
                .andExpect(jsonPath("$.data.items[0].mvRatio").value(1.0));
        mockMvc.perform(get("/api/analytics/trade/records")
                        .param("portIds", "P1").param("startDate", "2026-01-01")
                        .param("endDate", "2026-01-31").param("templateId", "10")
                        .param("page", "1").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].tradeId").value("T1"))
                .andExpect(jsonPath("$.data.total").value(1));
    }

    private static void assertBadRequest(org.junit.jupiter.api.function.Executable executable) {
        assertError(ErrorCode.BAD_REQUEST, executable);
    }

    private static void assertError(ErrorCode expected, org.junit.jupiter.api.function.Executable executable) {
        BizException ex = assertThrows(BizException.class, executable);
        assertEquals(expected, ex.getErrorCode());
    }

    private static HoldingItemDto holding(String portId, String secId, String accountClassType,
                                          BigDecimal fullMv) {
        HoldingItemDto item = new HoldingItemDto();
        item.setPortId(portId);
        item.setValidDate(D);
        item.setSecId(secId);
        item.setSecName("证券" + secId);
        item.setPenetrateType("00");
        item.setAccountClassType(accountClassType);
        item.setHoldingAmount(BigDecimal.TEN);
        item.setFullMv(fullMv);
        item.setFullCost(fullMv);
        item.setGainloss(BigDecimal.ZERO);
        item.setCcy("CNY");
        return item;
    }

    private static HoldingNetAssetDto netAsset(String portId, BigDecimal value) {
        HoldingNetAssetDto dto = new HoldingNetAssetDto();
        dto.setPortId(portId);
        dto.setNetAsset(value);
        return dto;
    }

    private static PortfolioItemDto portfolio(String portId, String portName) {
        PortfolioItemDto item = new PortfolioItemDto();
        item.setPortId(portId);
        item.setPortName(portName);
        return item;
    }

    private static MetricDefDto def(String code, String table, String column, String valueType,
                                    String entityGrain) {
        return new MetricDefDto(code, code, "CAT", "CAT", "GROUP", "PERCENT", 4, "",
                0, "", 1, "DIRECT_COLUMN", table, column, valueType, entityGrain);
    }

    private static ResolvedTemplate tpl(Long id, List<MetricDefDto> defs) {
        return new ResolvedTemplate(id, "测试模板", defs, List.of(), List.of("GROUP"));
    }
}
