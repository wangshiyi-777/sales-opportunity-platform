package com.company.sales.module.channel.controller.admin.aitoolcall;

import org.springframework.web.bind.annotation.*;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.constraints.*;
import jakarta.validation.*;
import jakarta.servlet.http.*;
import java.util.*;
import java.io.IOException;

import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import static com.company.sales.framework.common.pojo.CommonResult.success;

import com.company.sales.framework.excel.core.util.ExcelUtils;

import com.company.sales.framework.apilog.core.annotation.ApiAccessLog;
import static com.company.sales.framework.apilog.core.enums.OperateTypeEnum.*;

import com.company.sales.module.channel.controller.admin.aitoolcall.vo.*;
import com.company.sales.module.channel.dal.dataobject.aitoolcall.AiToolCallDO;
import com.company.sales.module.channel.service.aitoolcall.AiToolCallService;

@Tag(name = "管理后台 - AI受限工具调用及确认留痕")
@RestController
@RequestMapping("/channel/ai-tool-call")
@Validated
public class AiToolCallController {

    @Resource
    private AiToolCallService aiToolCallService;

    @GetMapping("/get")
    @Operation(summary = "获得AI受限工具调用及确认留痕")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:ai-tool-call:query')")
    public CommonResult<AiToolCallRespVO> getAiToolCall(@RequestParam("id") Long id) {
        AiToolCallDO aiToolCall = aiToolCallService.getAiToolCall(id);
        return success(BeanUtils.toBean(aiToolCall, AiToolCallRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得AI受限工具调用及确认留痕分页")
    @PreAuthorize("@ss.hasPermission('channel:ai-tool-call:query')")
    public CommonResult<PageResult<AiToolCallRespVO>> getAiToolCallPage(@Valid AiToolCallPageReqVO pageReqVO) {
        PageResult<AiToolCallDO> pageResult = aiToolCallService.getAiToolCallPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiToolCallRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出AI受限工具调用及确认留痕 Excel")
    @PreAuthorize("@ss.hasPermission('channel:ai-tool-call:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportAiToolCallExcel(@Valid AiToolCallPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<AiToolCallDO> list = aiToolCallService.getAiToolCallPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "AI受限工具调用及确认留痕.xls", "数据", AiToolCallRespVO.class,
                        BeanUtils.toBean(list, AiToolCallRespVO.class));
    }

}
