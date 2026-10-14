package com.company.sales.module.channel.controller.admin.notificationdraft;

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

import com.company.sales.module.channel.controller.admin.notificationdraft.vo.*;
import com.company.sales.module.channel.dal.dataobject.notificationdraft.NotificationDraftDO;
import com.company.sales.module.channel.service.notificationdraft.NotificationDraftService;

@Tag(name = "管理后台 - 待人工确认的外部消息")
@RestController
@RequestMapping("/channel/notification-draft")
@Validated
public class NotificationDraftController {

    @Resource
    private NotificationDraftService notificationDraftService;

    @GetMapping("/get")
    @Operation(summary = "获得待人工确认的外部消息")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:notification-draft:query')")
    public CommonResult<NotificationDraftRespVO> getNotificationDraft(@RequestParam("id") Long id) {
        NotificationDraftDO notificationDraft = notificationDraftService.getNotificationDraft(id);
        return success(BeanUtils.toBean(notificationDraft, NotificationDraftRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "创建外部消息草稿")
    @PreAuthorize("@ss.hasPermission('channel:notification-draft:create')")
    public CommonResult<Long> createNotificationDraft(@Valid @RequestBody NotificationDraftCreateReqVO createReqVO) {
        return success(notificationDraftService.createNotificationDraft(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改外部消息草稿（仅草稿状态）")
    @PreAuthorize("@ss.hasPermission('channel:notification-draft:update')")
    public CommonResult<Boolean> updateNotificationDraft(@Valid @RequestBody NotificationDraftUpdateReqVO updateReqVO) {
        notificationDraftService.updateNotificationDraft(updateReqVO);
        return success(true);
    }

    @PostMapping("/change-status")
    @Operation(summary = "外部消息状态迁移：草稿→已批准→已发送；草稿/已批准→已取消")
    @PreAuthorize("@ss.hasAnyPermissions('channel:notification-draft:update','channel:notification-draft:approve','channel:notification-draft:send')")
    public CommonResult<Boolean> changeNotificationDraftStatus(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO reqVO) {
        notificationDraftService.changeStatus(reqVO);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得待人工确认的外部消息分页")
    @PreAuthorize("@ss.hasPermission('channel:notification-draft:query')")
    public CommonResult<PageResult<NotificationDraftRespVO>> getNotificationDraftPage(@Valid NotificationDraftPageReqVO pageReqVO) {
        PageResult<NotificationDraftDO> pageResult = notificationDraftService.getNotificationDraftPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, NotificationDraftRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出待人工确认的外部消息 Excel")
    @PreAuthorize("@ss.hasPermission('channel:notification-draft:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportNotificationDraftExcel(@Valid NotificationDraftPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<NotificationDraftDO> list = notificationDraftService.getNotificationDraftPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "待人工确认的外部消息.xls", "数据", NotificationDraftRespVO.class,
                        BeanUtils.toBean(list, NotificationDraftRespVO.class));
    }

}
