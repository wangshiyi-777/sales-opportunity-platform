package com.company.sales.module.channel.controller.admin.nlquery;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.nlquery.vo.NlQueryAskReqVO;
import com.company.sales.module.channel.controller.admin.nlquery.vo.NlQueryRespVO;
import com.company.sales.module.channel.service.nlquery.ChannelNlQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 一句话问数据")
@RestController
@RequestMapping("/channel/nl-query")
@Validated
public class ChannelNlQueryController {

    @Resource
    private ChannelNlQueryService nlQueryService;

    @PostMapping("/ask")
    @Operation(summary = "一句话问数据：白名单意图，返回答案与所用固定 SQL（只读）")
    @PreAuthorize("@ss.hasPermission('channel:nl-query:ask')")
    public CommonResult<NlQueryRespVO> ask(@Valid @RequestBody NlQueryAskReqVO request) {
        return success(nlQueryService.ask(request.getQuestion()));
    }
}
