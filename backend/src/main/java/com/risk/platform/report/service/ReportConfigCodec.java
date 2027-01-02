package com.risk.platform.report.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.platform.report.dto.ReportConfigModels.ReportColumnDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportFilterDef;
import com.risk.platform.report.dto.ReportConfigModels.ReportMenuConfig;
import com.risk.platform.report.dto.ReportEnrichmentType;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/**
 * 台账配置 JSON 编解码与 SQL 摘要工具。
 */
public final class ReportConfigCodec {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<ReportEnrichmentType>> ENRICHMENT_LIST =
            new TypeReference<>() {};
    private static final TypeReference<List<ReportFilterDef>> FILTER_LIST =
            new TypeReference<>() {};
    private static final TypeReference<List<ReportColumnDef>> COLUMN_LIST =
            new TypeReference<>() {};

    private ReportConfigCodec() {
    }

    public static List<ReportEnrichmentType> parseEnrichmentTypes(String json) {
        return readList(json, ENRICHMENT_LIST, "enrichmentTypes");
    }

    public static List<ReportFilterDef> parseFilters(String json) {
        return readList(json, FILTER_LIST, "filters");
    }

    public static List<ReportColumnDef> parseColumns(String json) {
        return readList(json, COLUMN_LIST, "columns");
    }

    public static ReportMenuConfig parseMenuConfig(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readValue(json, ReportMenuConfig.class);
        } catch (JsonProcessingException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "台账菜单配置 JSON 解析失败", ex);
        }
    }

    public static String write(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "台账配置 JSON 序列化失败", ex);
        }
    }

    public static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(text == null ? new byte[0]
                    : text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private static <T> List<T> readList(String json, TypeReference<List<T>> type, String field) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<T> rows = MAPPER.readValue(json, type);
            return rows == null ? List.of() : rows;
        } catch (JsonProcessingException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "台账配置 " + field + " JSON 解析失败", ex);
        }
    }
}
