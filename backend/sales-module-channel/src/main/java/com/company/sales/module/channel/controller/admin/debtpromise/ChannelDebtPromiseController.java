package com.company.sales.module.channel.controller.admin.debtpromise;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseReminderVO;
import com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseRespVO;
import com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseSaveReqVO;
import com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseStatsVO;
import com.company.sales.module.channel.service.debt.ChannelDebtPromiseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 还款承诺跟踪")
@RestController
@RequestMapping("/channel/debt-promise")
@Validated
public class ChannelDebtPromiseController {

    @Resource
    private ChannelDebtPromiseService promiseService;

    @GetMapping("/list")
    @Operation(summary = "还款承诺列表（含逾期高亮）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<DebtPromiseRespVO>> list(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId,
                                                      @RequestParam(value = "status", required = false) String status) {
        return success(promiseService.list(channelPartyId, status));
    }

    @PostMapping("/create")
    @Operation(summary = "登记还款承诺")
    @PreAuthorize("@ss.hasPermission('channel:debt:create')")
    public CommonResult<Long> create(@Valid @RequestBody DebtPromiseSaveReqVO request) {
        return success(promiseService.create(request));
    }

    @PutMapping("/update")
    @Operation(summary = "修改还款承诺（含状态与兑现金额）")
    @PreAuthorize("@ss.hasPermission('channel:debt:create')")
    public CommonResult<Boolean> update(@Valid @RequestBody DebtPromiseSaveReqVO request) {
        promiseService.update(request);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除还款承诺")
    @PreAuthorize("@ss.hasPermission('channel:debt:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        promiseService.delete(id);
        return success(true);
    }

    @GetMapping("/stats")
    @Operation(summary = "按渠道统计承诺兑现率与平均延迟天数")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<DebtPromiseStatsVO>> stats(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(promiseService.stats(channelPartyId));
    }

    @GetMapping("/due-reminders")
    @Operation(summary = "到期提醒：待兑现且已到期或 3 天内到期的承诺")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<DebtPromiseReminderVO>> dueReminders(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(promiseService.dueReminders(channelPartyId));
    }
}
