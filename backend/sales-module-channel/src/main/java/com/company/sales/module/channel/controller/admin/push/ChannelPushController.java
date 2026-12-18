package com.company.sales.module.channel.controller.admin.push;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.push.vo.ChannelPushDigestRespVO;
import com.company.sales.module.channel.controller.admin.push.vo.ChannelPushEndpointSaveReqVO;
import com.company.sales.module.channel.dal.dataobject.push.PushEndpointDO;
import com.company.sales.module.channel.dal.dataobject.push.PushRoleGroupDO;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.push.ChannelPushDigestService;
import com.company.sales.module.channel.service.push.ChannelPushEndpointService;
import com.company.sales.module.channel.service.push.ChannelPushRoleGroupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

/**
 * 按角色主动推送（方向一）：站内看我的今日待办摘要 + 配置本人的企微 / 飞书 / 钉钉 Webhook。
 *
 * <p>Webhook 正文只给「类型中文名 + 项目名 + 到期日 / 逾期天数 + 站内链接」，
 * 金额明细只在站内 {@code my-digest} 下发，绝不外发。
 */
@Tag(name = "管理后台 - 按角色主动推送")
@RestController
@RequestMapping("/channel/push")
@Validated
public class ChannelPushController {

    @Resource
    private ChannelPushDigestService digestService;
    @Resource
    private ChannelPushEndpointService endpointService;
    @Resource
    private ChannelPushRoleGroupService roleGroupService;
    @Resource
    private ChannelBusinessGuard businessGuard;

    @GetMapping("/my-digest")
    @Operation(summary = "我的今日待办摘要（站内，可带金额）")
    @PreAuthorize("@ss.hasPermission('channel:task:query')")
    public CommonResult<ChannelPushDigestRespVO> myDigest() {
        ChannelPushDigestService.DigestResult result = digestService.digestFor(businessGuard.actor());
        return success(toResp(result));
    }

    @GetMapping("/endpoint/mine")
    @Operation(summary = "我的推送端点（Webhook 打码）")
    @PreAuthorize("@ss.hasPermission('channel:task:query')")
    public CommonResult<List<PushEndpointDO>> mine() {
        return success(endpointService.mine());
    }

    @PutMapping("/endpoint/mine")
    @Operation(summary = "保存本人的推送端点；回传打码值表示不修改该字段")
    @PreAuthorize("@ss.hasPermission('channel:task:update')")
    public CommonResult<Long> saveMine(@Valid @RequestBody ChannelPushEndpointSaveReqVO request) {
        PushEndpointDO entity = PushEndpointDO.builder()
                .platform(request.getPlatform())
                .webhookUrl(request.getWebhookUrl())
                .signSecret(request.getSignSecret())
                .enabled(request.getEnabled())
                .lockVersion(request.getLockVersion())
                .build();
        return success(endpointService.upsert(entity));
    }

    @PostMapping("/endpoint/test")
    @Operation(summary = "发一条不含业务数据的测试消息，验证 Webhook 是否通")
    @Parameter(name = "platform", description = "平台，可空（默认取本人第一个端点）")
    @PreAuthorize("@ss.hasPermission('channel:task:update')")
    public CommonResult<String> test(@RequestParam(value = "platform", required = false) String platform) {
        return success(endpointService.test(platform));
    }

    @GetMapping("/role-group/list")
    @Operation(summary = "角色群推送配置列表（Webhook / 密钥打码）")
    @PreAuthorize("@ss.hasPermission('channel:reminder-rule:query')")
    public CommonResult<List<PushRoleGroupDO>> roleGroupList() {
        return success(roleGroupService.list());
    }

    @PutMapping("/role-group/save")
    @Operation(summary = "保存角色群推送；回传打码值表示不修改该字段")
    @PreAuthorize("@ss.hasPermission('channel:reminder-rule:update')")
    public CommonResult<PushRoleGroupDO> roleGroupSave(@RequestBody PushRoleGroupDO request) {
        return success(roleGroupService.save(request));
    }

    @PostMapping("/role-group/test")
    @Operation(summary = "给某个角色群发一条不含业务数据的测试消息")
    @PreAuthorize("@ss.hasPermission('channel:reminder-rule:update')")
    public CommonResult<String> roleGroupTest(@RequestParam("id") Long id) {
        return success(roleGroupService.test(id));
    }

    @DeleteMapping("/role-group/delete")
    @Operation(summary = "删除某个角色群推送配置")
    @PreAuthorize("@ss.hasPermission('channel:reminder-rule:update')")
    public CommonResult<Boolean> roleGroupDelete(@RequestParam("id") Long id) {
        roleGroupService.delete(id);
        return success(true);
    }

    private static ChannelPushDigestRespVO toResp(ChannelPushDigestService.DigestResult result) {
        ChannelPushDigestRespVO vo = new ChannelPushDigestRespVO();
        vo.setText(result.text());
        vo.setItemCount(result.itemCount());
        List<ChannelPushDigestRespVO.Group> groups = new ArrayList<>();
        for (ChannelPushDigestService.DigestGroup group : result.groups()) {
            ChannelPushDigestRespVO.Group groupVo = new ChannelPushDigestRespVO.Group();
            groupVo.setKey(group.key());
            groupVo.setTitle(group.title());
            List<ChannelPushDigestRespVO.Item> items = new ArrayList<>();
            for (ChannelPushDigestService.DigestItem item : group.items()) {
                ChannelPushDigestRespVO.Item itemVo = new ChannelPushDigestRespVO.Item();
                itemVo.setTaskId(item.taskId());
                itemVo.setKind(item.kind());
                itemVo.setKindLabel(item.kindLabel());
                itemVo.setOpportunityId(item.opportunityId());
                itemVo.setOpportunityName(item.opportunityName());
                itemVo.setDueDate(item.dueDate());
                itemVo.setDaysLate(item.daysLate());
                itemVo.setAmount(item.amount());
                items.add(itemVo);
            }
            groupVo.setItems(items);
            groups.add(groupVo);
        }
        vo.setGroups(groups);
        return vo;
    }
}
