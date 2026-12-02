package com.company.sales.module.channel.controller.admin.similarproject;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.similarproject.vo.SimilarProjectRespVO;
import com.company.sales.module.channel.service.similarproject.ChannelSimilarProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 相似项目参考")
@RestController
@RequestMapping("/channel/similar-projects")
@Validated
public class ChannelSimilarProjectController {

    @Resource
    private ChannelSimilarProjectService similarProjectService;

    @GetMapping
    @Operation(summary = "按名称相似度或同一渠道查找历史相似项目")
    @PreAuthorize("@ss.hasPermission('channel:finance:presales')")
    public CommonResult<List<SimilarProjectRespVO>> list(@RequestParam("opportunityId") Long opportunityId) {
        return success(similarProjectService.list(opportunityId));
    }
}
