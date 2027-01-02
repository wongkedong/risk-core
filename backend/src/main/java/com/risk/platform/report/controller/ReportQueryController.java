package com.risk.platform.report.controller;

import com.risk.common.Result;
import com.risk.platform.audit.AuditCategory;
import com.risk.platform.audit.AuditLog;
import com.risk.platform.report.exec.CkReportExecutor;
import com.risk.platform.report.exec.ReportPublishedCache;
import com.risk.platform.report.exec.TabularDtos.ReportQueryRequest;
import com.risk.platform.report.exec.TabularDtos.TabularPageResponse;
import com.risk.platform.report.exec.UnifiedReportMenuDto;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;

/**
 * 业务端已发布台账接口：统一菜单下发、分页查询与流式 CSV 导出（仅登录态）。
 */
@RestController
public class ReportQueryController {

    private final ReportPublishedCache reportPublishedCache;
    private final CkReportExecutor ckReportExecutor;

    public ReportQueryController(ReportPublishedCache reportPublishedCache,
                                 CkReportExecutor ckReportExecutor) {
        this.reportPublishedCache = reportPublishedCache;
        this.ckReportExecutor = ckReportExecutor;
    }

    @GetMapping("/api/reports/menus")
    public Result<List<UnifiedReportMenuDto>> listMenus() {
        return Result.ok(reportPublishedCache.listMenus());
    }

    @AuditLog(category = AuditCategory.QUERY, action = "台账报表查询")
    @PostMapping("/api/reports/{reportCode}/query")
    public Result<TabularPageResponse> query(@PathVariable("reportCode") String reportCode,
                                             @RequestBody ReportQueryRequest request) {
        return Result.ok(ckReportExecutor.query(reportCode, request));
    }

    @AuditLog(category = AuditCategory.EXPORT, action = "台账报表导出")
    @PostMapping("/api/reports/{reportCode}/export")
    public void export(@PathVariable("reportCode") String reportCode,
                       @RequestBody ReportQueryRequest request,
                       HttpServletResponse response) throws IOException {
        ckReportExecutor.export(reportCode, request, response);
    }
}
