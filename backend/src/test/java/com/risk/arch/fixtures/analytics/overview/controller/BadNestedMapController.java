package com.risk.arch.fixtures.analytics.overview.controller;

import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 违规样本：Controller 返回泛型实参中含 Map 的类型。 */
@RestController
public class BadNestedMapController {
    public List<Map<String, Object>> overview() {
        return List.of();
    }
}
