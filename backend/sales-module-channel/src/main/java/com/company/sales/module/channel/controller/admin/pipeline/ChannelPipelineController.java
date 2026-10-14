package com.company.sales.module.channel.controller.admin.pipeline;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineRespVO;
import com.company.sales.module.channel.service.pipeline.ChannelPipelineQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 业务链路查询")
@RestController
@RequestMapping("/channel/pipeline")
@Validated
public class ChannelPipelineController {

    @Resource
    private ChannelPipelineQueryService pipelineQueryService;

    @GetMapping("/query")
    @Operation(summary = "按固定口径查询卡在某一步的项目：未签合同/签了没开票/开票未收款/逾期/停滞/待签/未排应收")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<ChannelPipelineRespVO> query(@Valid ChannelPipelineReqVO request) {
        return success(pipelineQueryService.query(request));
    }
}
