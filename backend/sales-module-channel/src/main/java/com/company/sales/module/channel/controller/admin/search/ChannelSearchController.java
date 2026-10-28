package com.company.sales.module.channel.controller.admin.search;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.service.search.ChannelSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 全局搜索")
@RestController
@RequestMapping("/channel/search")
public class ChannelSearchController {

    @Resource
    private ChannelSearchService searchService;

    @GetMapping
    @Operation(summary = "全局搜索（Ctrl+K）：商机、客户/渠道、合同、交付项目")
    @Parameter(name = "keyword", description = "关键词：名称或编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<List<Map<String, Object>>> search(@RequestParam("keyword") String keyword) {
        return success(searchService.search(keyword));
    }
}
