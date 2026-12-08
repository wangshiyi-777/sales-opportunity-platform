package com.company.sales.module.channel.controller.admin.followup;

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

import com.company.sales.module.channel.controller.admin.followup.vo.*;
import com.company.sales.module.channel.dal.dataobject.followup.FollowUpDO;
import com.company.sales.module.channel.service.followup.FollowUpService;

@Tag(name = "管理后台 - 商机跟进记录")
@RestController
@RequestMapping("/channel/follow-up")
@Validated
public class FollowUpController {

    @Resource
    private FollowUpService followUpService;
    @Resource
    private com.company.sales.module.channel.service.task.ChannelFollowUpTaskService followUpTaskService;

    @PostMapping("/create")
    @Operation(summary = "创建商机跟进记录")
    @PreAuthorize("@ss.hasPermission('channel:follow-up:create')")
    public CommonResult<Long> createFollowUp(@Valid @RequestBody FollowUpSaveReqVO reqVO) {
        return success(followUpService.createFollowUp(reqVO));
    }

    @PostMapping("/to-task")
    @Operation(summary = "把这条跟进的下一步生成待办（幂等，同一份跟进只一条）")
    @Parameter(name = "id", description = "跟进编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:follow-up:create')")
    public CommonResult<Long> toTask(@RequestParam("id") Long id) {
        FollowUpDO followUp = followUpService.getFollowUp(id);
        if (followUp == null) {
            return success((Long) null);
        }
        FollowUpSaveReqVO request = BeanUtils.toBean(followUp, FollowUpSaveReqVO.class);
        return success(followUpTaskService.createForFollowUp(id, request));
    }

    @PutMapping("/update")
    @Operation(summary = "更新商机跟进记录")
    @PreAuthorize("@ss.hasPermission('channel:follow-up:update')")
    public CommonResult<Boolean> updateFollowUp(@Valid @RequestBody FollowUpSaveReqVO reqVO) {
        followUpService.updateFollowUp(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除商机跟进记录")
    @PreAuthorize("@ss.hasPermission('channel:follow-up:delete')")
    public CommonResult<Boolean> deleteFollowUp(@RequestParam("id") Long id) {
        followUpService.deleteFollowUp(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得商机跟进记录")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:follow-up:query')")
    public CommonResult<FollowUpRespVO> getFollowUp(@RequestParam("id") Long id) {
        FollowUpDO followUp = followUpService.getFollowUp(id);
        return success(BeanUtils.toBean(followUp, FollowUpRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得商机跟进记录分页")
    @PreAuthorize("@ss.hasPermission('channel:follow-up:query')")
    public CommonResult<PageResult<FollowUpRespVO>> getFollowUpPage(@Valid FollowUpPageReqVO pageReqVO) {
        PageResult<FollowUpDO> pageResult = followUpService.getFollowUpPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, FollowUpRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出商机跟进记录 Excel")
    @PreAuthorize("@ss.hasPermission('channel:follow-up:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportFollowUpExcel(@Valid FollowUpPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<FollowUpDO> list = followUpService.getFollowUpPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "商机跟进记录.xls", "数据", FollowUpRespVO.class,
                        BeanUtils.toBean(list, FollowUpRespVO.class));
    }

}
