package com.company.sales.module.channel.controller.admin.common;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.service.common.ChannelNameService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.Size;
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
     * 只要求登录；返回结果受渠道数据权限约束，无权查看的记录不返回名称。
     */
    @GetMapping("/names")
    @Operation(summary = "按编号批量获取业务对象名称（party/opportunity/contract/project/solution/quote/acceptance/change/receipt/receivable-plan）")
    public CommonResult<Map<Long, String>> names(@RequestParam("type") String type,
                                                 @RequestParam("ids") @Size(max = 200, message = "单次最多 200 个编号") List<Long> ids) {
        return success(nameService.names(type, ids));
    }
}
