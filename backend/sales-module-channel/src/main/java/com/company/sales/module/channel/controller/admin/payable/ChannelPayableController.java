package com.company.sales.module.channel.controller.admin.payable;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.payable.vo.PayableRespVO;
import com.company.sales.module.channel.controller.admin.payable.vo.PayableSaveReqVO;
import com.company.sales.module.channel.service.payable.ChannelPayableService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 背靠背应付")
@RestController
@RequestMapping("/channel/payable")
@Validated
public class ChannelPayableController {

    @Resource
    private ChannelPayableService payableService;

    @GetMapping("/list")
    @Operation(summary = "应付列表，可按状态筛选")
    @PreAuthorize("@ss.hasPermission('channel:payable:query')")
    public CommonResult<List<PayableRespVO>> list(@RequestParam(value = "status", required = false) String status) {
        return success(payableService.list(status));
    }

    @GetMapping("/due")
    @Operation(summary = "回款已到、可付款的待付记录")
    @PreAuthorize("@ss.hasPermission('channel:payable:query')")
    public CommonResult<List<PayableRespVO>> due() {
        return success(payableService.due());
    }

    @PostMapping("/create")
    @Operation(summary = "新增应付")
    @PreAuthorize("@ss.hasPermission('channel:payable:create')")
    public CommonResult<Long> create(@Valid @RequestBody PayableSaveReqVO request) {
        return success(payableService.create(request));
    }

    @PutMapping("/update")
    @Operation(summary = "修改应付（含标记已付）")
    @PreAuthorize("@ss.hasPermission('channel:payable:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody PayableSaveReqVO request) {
        payableService.update(request);
        return success(true);
    }

    @PutMapping("/confirm-pay")
    @Operation(summary = "确认付款")
    @PreAuthorize("@ss.hasPermission('channel:payable:update')")
    public CommonResult<Boolean> confirmPay(@RequestParam("id") Long id,
            @RequestParam(value = "allowAdvanceFunding", defaultValue = "false") boolean allowAdvanceFunding) {
        payableService.confirmPay(id, allowAdvanceFunding);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除应付")
    @PreAuthorize("@ss.hasPermission('channel:payable:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        payableService.delete(id);
        return success(true);
    }
}
