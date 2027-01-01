package com.risk.arch.fixtures.analytics.overview.controller;

import org.springframework.web.bind.annotation.RestController;

/** 合规样本：Controller 使用强类型返回。 */
@RestController
public class GoodController {
    public String overview() {
        return "ok";
    }
}
