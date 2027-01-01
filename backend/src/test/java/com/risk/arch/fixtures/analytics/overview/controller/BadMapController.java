package com.risk.arch.fixtures.analytics.overview.controller;

import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 违规样本：Controller 直接返回裸 Map。 */
@RestController
public class BadMapController {
    public Map<String, Object> overview() {
        return Map.of();
    }
}
