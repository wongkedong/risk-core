package com.risk.analytics.holding.dto;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;

import java.util.Locale;

/**
 * 资产配置可切换分类维度枚举：绑定物理来源表与列名。
 */
public enum AllocationDimension {

    SEC_TYPE("金融产品大类", "dwd_ast_info", "SEC_TYPE"),
    SEC_TYPE2("金融产品二级分类", "dwd_ast_info", "SEC_TYPE2"),
    INDUSTRY_SW("申万一级行业", "dwd_ast_info", "INDUSTRY_SW"),
    ACCOUNT_CLASS_TYPE("会计分类", "vw_tag_val_pt_detail", "ACCOUNT_CLASS_TYPE"),
    CURRENCY("币种", "vw_tag_val_pt_detail", "CURRENCY");

    private final String displayName;
    private final String sourceTable;
    private final String sourceColumn;

    AllocationDimension(String displayName, String sourceTable, String sourceColumn) {
        this.displayName = displayName;
        this.sourceTable = sourceTable;
        this.sourceColumn = sourceColumn;
    }

    public String displayName() {
        return displayName;
    }

    public String sourceTable() {
        return sourceTable;
    }

    public String sourceColumn() {
        return sourceColumn;
    }

    public boolean usesAssetTable() {
        return "dwd_ast_info".equals(sourceTable);
    }

    public static AllocationDimension parse(String value) {
        if (value == null || value.isBlank()) {
            return SEC_TYPE;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的分类维度: " + value);
        }
    }
}
