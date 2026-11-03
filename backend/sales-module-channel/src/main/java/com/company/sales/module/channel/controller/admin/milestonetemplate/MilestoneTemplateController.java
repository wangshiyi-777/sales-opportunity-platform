package com.company.sales.module.channel.controller.admin.milestonetemplate;

import org.springframework.web.bind.annotation.*;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.*;
import java.util.*;
import java.util.stream.Collectors;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import static com.company.sales.framework.common.pojo.CommonResult.success;

import cn.hutool.json.JSONUtil;

import com.company.sales.module.channel.controller.admin.milestonetemplate.vo.*;
import com.company.sales.module.channel.dal.dataobject.milestonetemplate.MilestoneTemplateDO;
import com.company.sales.module.channel.service.milestonetemplate.MilestoneTemplateService;

@Tag(name = "管理后台 - 里程碑模板")
@RestController
@RequestMapping("/channel/milestone-template")
@Validated
public class MilestoneTemplateController {

    @Resource
    private MilestoneTemplateService milestoneTemplateService;

    @GetMapping("/list")
    @Operation(summary = "获得里程碑模板列表（默认模板在前）")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:query')")
    public CommonResult<List<MilestoneTemplateRespVO>> getList() {
        List<MilestoneTemplateDO> list = milestoneTemplateService.getList();
        return success(list.stream().map(this::toRespVO).collect(Collectors.toList()));
    }

    @GetMapping("/get")
    @Operation(summary = "获得里程碑模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:query')")
    public CommonResult<MilestoneTemplateRespVO> get(@RequestParam("id") Long id) {
        return success(toRespVO(milestoneTemplateService.get(id)));
    }

    @PostMapping("/create")
    @Operation(summary = "创建里程碑模板")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:create')")
    public CommonResult<Long> create(@Valid @RequestBody MilestoneTemplateSaveReqVO createReqVO) {
        createReqVO.setId(null);
        return success(milestoneTemplateService.create(createReqVO));
    }

    @PostMapping("/update")
    @Operation(summary = "更新里程碑模板")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:create')")
    public CommonResult<Boolean> update(@Valid @RequestBody MilestoneTemplateSaveReqVO updateReqVO) {
        milestoneTemplateService.update(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除里程碑模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:create')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        milestoneTemplateService.delete(id);
        return success(true);
    }

    @PostMapping("/set-default")
    @Operation(summary = "设为默认里程碑模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:create')")
    public CommonResult<Boolean> setDefault(@RequestParam("id") Long id) {
        milestoneTemplateService.setDefault(id);
        return success(true);
    }

    /** 把 DO 的 steps JSON 字符串还原成数组返回给前端 */
    private MilestoneTemplateRespVO toRespVO(MilestoneTemplateDO template) {
        if (template == null) {
            return null;
        }
        MilestoneTemplateRespVO vo = BeanUtils.toBean(template, MilestoneTemplateRespVO.class);
        String steps = template.getSteps();
        vo.setSteps(steps == null || steps.isBlank() ? null : JSONUtil.parseArray(steps));
        return vo;
    }

}
