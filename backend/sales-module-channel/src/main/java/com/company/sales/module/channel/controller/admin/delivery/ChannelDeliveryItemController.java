package com.company.sales.module.channel.controller.admin.delivery;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

/**
 * 交付修改 / 任务池（二期 §2.3）：范围门禁、四步流转、交期预警、客户同步清单。
 */
@Tag(name = "管理后台 - 交付修改任务池")
@RestController
@RequestMapping("/channel/delivery-item")
@Validated
public class ChannelDeliveryItemController {

    @Resource
    private ChannelDeliveryItemService itemService;

    @Resource
    private com.company.sales.module.channel.service.delivery.ChannelDeliveryItemQuickService quickService;

    @GetMapping("/list")
    @Operation(summary = "项目下的交付事项")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @Parameter(name = "status", description = "todo/doing/to_verify/closed，不传返回全部")
    @PreAuthorize("@ss.hasPermission('channel:delivery-item:query')")
    public CommonResult<List<Map<String, Object>>> list(@RequestParam("projectId") Long projectId,
            @RequestParam(value = "status", required = false) String status) {
        return success(itemService.list(projectId, status));
    }

    @GetMapping("/mine")
    @Operation(summary = "指派给我的未关闭事项（个人工作台）")
    @PreAuthorize("@ss.hasPermission('channel:delivery-item:query')")
    public CommonResult<List<Map<String, Object>>> mine() {
        return success(itemService.mine());
    }

    @PostMapping("/create")
    @Operation(summary = "登记交付事项（可批量），自动判定范围门禁")
    @PreAuthorize("@ss.hasPermission('channel:delivery-item:create')")
    public CommonResult<List<Long>> create(@Valid @RequestBody ChannelDeliveryItemService.CreateRequest request) {
        return success(itemService.create(request));
    }

    @PutMapping("/change-status")
    @Operation(summary = "流转：待处理 → 处理中 → 待验证 → 已关闭")
    @PreAuthorize("@ss.hasAnyPermissions('channel:delivery-item:update', 'channel:delivery-item:update-status')")
    public CommonResult<Boolean> changeStatus(@Valid @RequestBody ChannelDeliveryItemService.StatusRequest request) {
        itemService.changeStatus(request);
        return success(true);
    }

    @PutMapping("/decide-gate")
    @Operation(summary = "范围拍板：转正式变更 / 批准免费赠送（计入项目赠送人天）")
    @PreAuthorize("@ss.hasPermission('channel:delivery-item:gate')")
    public CommonResult<Boolean> decideGate(@Valid @RequestBody ChannelDeliveryItemService.GateRequest request) {
        itemService.decideGate(request);
        return success(true);
    }

    @PutMapping("/assign")
    @Operation(summary = "行内极速指派 / 改截止日（需派单权）")
    @PreAuthorize("@ss.hasPermission('channel:delivery-item:create')")
    public CommonResult<Boolean> assign(@Valid @RequestBody com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService.AssignRequest request) {
        quickService.assign(request.id(), request.assigneeUserId(), request.dueDate());
        return success(true);
    }

    @PutMapping("/advance")
    @Operation(summary = "行内一键流转（本人凭 update-status 即可，替别人流转需派单权）")
    @PreAuthorize("@ss.hasPermission('channel:delivery-item:update-status') or @ss.hasPermission('channel:delivery-item:update') or @ss.hasPermission('channel:delivery-item:create')")
    public CommonResult<Boolean> advance(@Valid @RequestBody com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService.AdvanceRequest request) {
        quickService.advance(request.id(), request.status(), request.actualManDays());
        return success(true);
    }

    @GetMapping("/counts")
    @Operation(summary = "交付事项按状态分组计数（待办 / 处理中 / 待验证 / 超范围待拍板）")
    @PreAuthorize("@ss.hasPermission('channel:delivery-item:query')")
    public CommonResult<Map<String, Integer>> counts(@RequestParam("projectId") Long projectId) {
        return success(quickService.counts(projectId));
    }

    @GetMapping("/due-risks")
    @Operation(summary = "交期风险：3 天内到期且名下仍有未关闭事项的里程碑")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:delivery-item:query')")
    public CommonResult<List<Map<String, Object>>> dueRisks(@RequestParam("projectId") Long projectId) {
        return success(itemService.dueRisks(projectId));
    }

    @GetMapping("/customer-export")
    @Operation(summary = "导出客户核对表 Excel（已脱敏：无人天、成本、赠送标记）")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:delivery-item:query')")
    public void customerExport(@RequestParam("projectId") Long projectId,
            jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
        com.company.sales.framework.excel.core.util.ExcelUtils.write(response, "客户核对表.xlsx", "修改与任务",
                com.company.sales.module.channel.controller.admin.delivery.vo.DeliveryItemCustomerExportVO.class,
                itemService.customerExportRows(projectId));
    }

    @GetMapping("/customer-reply")
    @Operation(summary = "生成脱敏版客户同步清单（不含人天、成本、赠送标记）")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:delivery-item:query')")
    public CommonResult<Map<String, String>> customerReply(@RequestParam("projectId") Long projectId) {
        return success(itemService.customerReply(projectId));
    }
}
