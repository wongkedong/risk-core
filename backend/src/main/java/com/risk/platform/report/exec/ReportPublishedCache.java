package com.risk.platform.report.exec;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.report.dto.ReportConfigModels.ReportColumnDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportFilterDef;
import com.risk.platform.report.dto.ReportEnrichmentType;
import com.risk.platform.report.dto.ReportDateMode;
import com.risk.platform.report.entity.SysReportDefEntity;
import com.risk.platform.report.entity.SysReportVersionEntity;
import com.risk.platform.report.mapper.mysql.ReportAdminMapper;
import com.risk.platform.report.service.ReportConfigCodec;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 已发布台账不可变快照内存缓存：仅加载 PUBLISHED 状态且指向有效发布版本的快照。
 */
@Component
public class ReportPublishedCache {

    private static final String STATUS_PUBLISHED = "PUBLISHED";

    private final ReportAdminMapper reportAdminMapper;
    private volatile Map<String, PublishedReport> cache;

    public ReportPublishedCache(ReportAdminMapper reportAdminMapper) {
        this.reportAdminMapper = reportAdminMapper;
    }

    /** 发布/下线/回滚后立即重建全部已发布快照缓存。 */
    public synchronized void refresh() {
        cache = load();
    }

    public PublishedReport findPublished(String reportCode) {
        Map<String, PublishedReport> current = current();
        PublishedReport report = reportCode == null ? null : current.get(reportCode.trim());
        if (report == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "台账未发布或已下线: " + reportCode);
        }
        return report;
    }

    public List<PublishedReport> listPublished() {
        return List.copyOf(current().values());
    }

    public List<UnifiedReportMenuDto> listMenus() {
        return current().values().stream()
                .filter(report -> report.menuConfig() != null)
                .sorted(Comparator
                        .comparing((PublishedReport report) -> report.menuConfig().sortOrder() == null
                                ? Integer.MAX_VALUE : report.menuConfig().sortOrder())
                        .thenComparing(report -> report.menuConfig().menuCode() == null
                                ? "" : report.menuConfig().menuCode()))
                .map(this::toMenuDto)
                .toList();
    }

    private UnifiedReportMenuDto toMenuDto(PublishedReport report) {
        return new UnifiedReportMenuDto(
                report.menuConfig().menuCode(),
                report.menuConfig().menuName(),
                report.menuConfig().menuType(),
                report.menuConfig().groupKey(),
                report.menuConfig().parentMenuKey(),
                report.menuConfig().routePath(),
                report.menuConfig().contextMode(),
                report.menuConfig().permissionCode(),
                report.menuConfig().sortOrder(),
                report.reportCode(),
                report.dateMode(),
                report.filters()
        );
    }

    private Map<String, PublishedReport> current() {
        Map<String, PublishedReport> current = cache;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (cache == null) {
                cache = load();
            }
            return cache;
        }
    }

    private Map<String, PublishedReport> load() {
        List<SysReportDefEntity> defs = reportAdminMapper.listReports();
        Map<String, PublishedReport> loaded = new LinkedHashMap<>();
        if (defs == null) {
            return Map.copyOf(loaded);
        }
        for (SysReportDefEntity def : defs) {
            if (def == null || def.getReportCode() == null
                    || !STATUS_PUBLISHED.equals(def.getStatus())
                    || def.getPublishedVersionNo() == null) {
                continue;
            }
            SysReportVersionEntity version = reportAdminMapper.findVersion(
                    def.getReportCode(), def.getPublishedVersionNo());
            if (version != null) {
                loaded.put(def.getReportCode(), toPublished(version));
            }
        }
        return Map.copyOf(loaded);
    }

    private PublishedReport toPublished(SysReportVersionEntity version) {
        return new PublishedReport(
                version.getReportCode(),
                version.getReportName(),
                version.getSqlTemplate(),
                ReportDateMode.fromValue(version.getDateMode()),
                ReportConfigCodec.parseEnrichmentTypes(version.getEnrichmentTypesJson()),
                ReportConfigCodec.parseFilters(version.getFiltersJson()),
                ReportConfigCodec.parseColumns(version.getColumnsJson()),
                ReportConfigCodec.parseMenuConfig(version.getMenuConfigJson()),
                version.getRemark(),
                version.getVersionNo()
        );
    }

    /** 不可变发布快照领域对象。 */
    public record PublishedReport(
            String reportCode,
            String reportName,
            String sqlTemplate,
            ReportDateMode dateMode,
            List<ReportEnrichmentType> enrichmentTypes,
            List<ReportFilterDef> filters,
            List<ReportColumnDef> columns,
            com.risk.platform.report.dto.ReportConfigModels.ReportMenuConfig menuConfig,
            String remark,
            Integer versionNo
    ) {
    }
}
