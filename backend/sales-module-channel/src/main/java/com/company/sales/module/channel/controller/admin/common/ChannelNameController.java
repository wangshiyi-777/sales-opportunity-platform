package com.company.sales.module.channel.controller.admin.common;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.service.common.ChannelNameService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 渠道业务名称解析")
@RestController
@RequestMapping("/channel/common")
@Validated
public class ChannelNameController {

    @Resource
    private ChannelNameService nameService;

    /**
     * 按编号批量解析业务对象名称。
     *
     * <p>F-01：不能再只要求登录。名称可用于跨页拼接敏感信息（渠道商、报价结算额），
     * 必须挂上渠道业务查询权限（7 个渠道角色都持有 {@code channel:opportunity:query}），
     * 再叠加服务层按「这一单」的单据关系脱敏，两层都过才给真名/真金额。
     */
    @GetMapping("/names")
    @Operation(summary = "按编号批量获取业务对象名称（party/opportunity/contract/project/solution/quote/acceptance/change/receipt/receivable-plan）")
    @PreAuthorize("@ss.hasAnyPermissions('channel:opportunity:query', 'channel:party:query',"
            + " 'channel:finance:contract', 'channel:receipt:query', 'channel:receipt-allocation:query')")
    public CommonResult<Map<Long, String>> names(@RequestParam("type") String type,
                                                 @RequestParam("ids") @Size(max = 200, message = "单次最多 200 个编号") List<Long> ids) {
        return success(nameService.names(type, ids));
    }
}
