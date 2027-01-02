package com.risk.platform.report.mapper.mysql;

import com.risk.platform.report.entity.SysReportDefEntity;
import com.risk.platform.report.entity.SysReportVersionEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 台账草稿与不可变发布快照 MySQL Mapper（白名单 SQL）。
 */
public interface ReportAdminMapper {

    List<SysReportDefEntity> listReports();

    SysReportDefEntity findByCode(@Param("reportCode") String reportCode);

    int insertReport(SysReportDefEntity entity);

    int updateDraft(SysReportDefEntity entity);

    int updateDryRunHash(@Param("reportCode") String reportCode,
                         @Param("lastDryRunHash") String lastDryRunHash,
                         @Param("updatedBy") String updatedBy);

    int updatePublishState(@Param("reportCode") String reportCode,
                           @Param("status") String status,
                           @Param("publishedVersionNo") Integer publishedVersionNo,
                           @Param("updatedBy") String updatedBy);

    int deleteReport(@Param("reportCode") String reportCode);

    int deleteVersions(@Param("reportCode") String reportCode);

    List<SysReportVersionEntity> listVersions(@Param("reportCode") String reportCode);

    Integer findMaxVersionNo(@Param("reportCode") String reportCode);

    SysReportVersionEntity findVersion(@Param("reportCode") String reportCode,
                                       @Param("versionNo") Integer versionNo);

    int insertVersion(SysReportVersionEntity entity);
}
