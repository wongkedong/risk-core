package com.risk.platform.metric.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.risk.common.BizException;
import com.risk.common.ErrorCode;

import java.util.List;

/**
 * 模板指标编码 JSON 数组编解码工具。
 */
final class MetricTemplateJson {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {};

    private MetricTemplateJson() {
    }

    static List<String> parseCodes(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return OBJECT_MAPPER.readValue(json, STRING_LIST);
        } catch (JsonProcessingException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "模板指标配置解析失败", ex);
        }
    }

    static String toJson(List<String> codes) {
        try {
            return OBJECT_MAPPER.writeValueAsString(codes);
        } catch (JsonProcessingException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "模板指标配置序列化失败", ex);
        }
    }
}
