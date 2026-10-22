package com.company.sales.module.channel.dal.mysql.importclue;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.importclue.ImportClueDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Excel 备注待确认线索 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ImportClueMapper extends BaseMapperX<ImportClueDO> {

    default ImportClueDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ImportClueDO>().eq(ImportClueDO::getId, id).last("FOR UPDATE"));
    }

    default ImportClueDO selectByUnique(Long opportunityId, String textHash) {
        return selectOne(new LambdaQueryWrapperX<ImportClueDO>()
                .eq(ImportClueDO::getOpportunityId, opportunityId)
                .eq(ImportClueDO::getTextHash, textHash));
    }

    default List<ImportClueDO> selectByOpportunity(Long opportunityId) {
        return selectList(new LambdaQueryWrapperX<ImportClueDO>()
                .eq(ImportClueDO::getOpportunityId, opportunityId)
                .orderByAsc(ImportClueDO::getStatus)
                .orderByDesc(ImportClueDO::getClueDate)
                .orderByDesc(ImportClueDO::getId));
    }

    /**
     * 待确认 → 已采纳 → 已忽略，日期倒序；最多 500 条。
     * 可见性由数据权限规则（channel_import_clue → opportunity_id）保证。
     */
    default List<ImportClueDO> selectVisibleList(String status, Long opportunityId) {
        return selectList(new LambdaQueryWrapperX<ImportClueDO>()
                .eqIfPresent(ImportClueDO::getStatus, status)
                .eqIfPresent(ImportClueDO::getOpportunityId, opportunityId)
                .last("ORDER BY FIELD(status,'pending','adopted','ignored'), clue_date DESC, id DESC LIMIT 500"));
    }

}
