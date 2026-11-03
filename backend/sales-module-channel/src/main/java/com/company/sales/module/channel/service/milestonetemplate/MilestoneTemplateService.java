package com.company.sales.module.channel.service.milestonetemplate;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.milestonetemplate.vo.*;
import com.company.sales.module.channel.dal.dataobject.milestonetemplate.MilestoneTemplateDO;

/**
 * 里程碑模板 Service 接口
 *
 * @author 渠道经营平台
 */
public interface MilestoneTemplateService {

    /**
     * 获得全部里程碑模板（默认模板在前，其余按编号升序）
     *
     * @return 里程碑模板列表
     */
    List<MilestoneTemplateDO> getList();

    /**
     * 获得里程碑模板
     *
     * @param id 编号
     * @return 里程碑模板
     */
    MilestoneTemplateDO get(Long id);

    /**
     * 创建里程碑模板
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long create(@Valid MilestoneTemplateSaveReqVO createReqVO);

    /**
     * 更新里程碑模板
     *
     * @param updateReqVO 更新信息
     */
    void update(@Valid MilestoneTemplateSaveReqVO updateReqVO);

    /**
     * 删除里程碑模板
     *
     * @param id 编号
     */
    void delete(Long id);

    /**
     * 设为默认模板：先清空该租户全部默认标记，再把指定模板置为默认
     *
     * @param id 编号
     */
    void setDefault(Long id);

}
