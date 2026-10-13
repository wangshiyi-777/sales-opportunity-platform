package com.company.sales.module.channel.controller.admin.reminderrule;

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

import com.company.sales.module.channel.controller.admin.reminderrule.vo.*;
import com.company.sales.module.channel.dal.dataobject.reminderrule.ReminderRuleDO;
import com.company.sales.module.channel.service.reminderrule.ReminderRuleService;

@Tag(name = "管理后台 - 租户业务提醒规则")
@RestController
@RequestMapping("/channel/reminder-rule")
@Validated
public class ReminderRuleController {

    @Resource
    private ReminderRuleService reminderRuleService;

    @PostMapping("/create")
    @Operation(summary = "创建租户业务提醒规则")
    @PreAuthorize("@ss.hasPermission('channel:reminder-rule:create')")
    public CommonResult<Long> createReminderRule(@Valid @RequestBody ReminderRuleSaveReqVO createReqVO) {
        createReqVO.setId(null);
        return success(reminderRuleService.createReminderRule(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新租户业务提醒规则")
    @PreAuthorize("@ss.hasPermission('channel:reminder-rule:update')")
    public CommonResult<Boolean> updateReminderRule(@Valid @RequestBody ReminderRuleSaveReqVO updateReqVO) {
        if (updateReqVO.getId() == null) {
            throw com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.UPDATE_ID_REQUIRED);
        }
        reminderRuleService.updateReminderRule(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除租户业务提醒规则")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:reminder-rule:delete')")
    public CommonResult<Boolean> deleteReminderRule(@RequestParam("id") Long id) {
        reminderRuleService.deleteReminderRule(id);
        return success(true);
    }


    @GetMapping("/get")
    @Operation(summary = "获得租户业务提醒规则")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:reminder-rule:query')")
    public CommonResult<ReminderRuleRespVO> getReminderRule(@RequestParam("id") Long id) {
        ReminderRuleDO reminderRule = reminderRuleService.getReminderRule(id);
        return success(BeanUtils.toBean(reminderRule, ReminderRuleRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得租户业务提醒规则分页")
    @PreAuthorize("@ss.hasPermission('channel:reminder-rule:query')")
    public CommonResult<PageResult<ReminderRuleRespVO>> getReminderRulePage(@Valid ReminderRulePageReqVO pageReqVO) {
        PageResult<ReminderRuleDO> pageResult = reminderRuleService.getReminderRulePage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ReminderRuleRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出租户业务提醒规则 Excel")
    @PreAuthorize("@ss.hasPermission('channel:reminder-rule:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportReminderRuleExcel(@Valid ReminderRulePageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ReminderRuleDO> list = reminderRuleService.getReminderRulePage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "租户业务提醒规则.xls", "数据", ReminderRuleRespVO.class,
                        BeanUtils.toBean(list, ReminderRuleRespVO.class));
    }

}
