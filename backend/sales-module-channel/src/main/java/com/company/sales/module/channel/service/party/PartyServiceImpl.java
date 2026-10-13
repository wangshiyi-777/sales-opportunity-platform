package com.company.sales.module.channel.service.party;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.party.vo.*;
import com.company.sales.module.channel.dal.dataobject.party.PartyDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.party.PartyMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 参与主体（个人或组织） Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class PartyServiceImpl implements PartyService {

    @Resource
    private PartyMapper partyMapper;

    @Resource
    private com.company.sales.module.channel.service.ChannelBasicDataGuard basicDataGuard;

    @Override
    public Long createParty(PartySaveReqVO createReqVO) {
        basicDataGuard.validateOwner(createReqVO.getOwnerUserId());
        createReqVO.setId(null);
        // 插入
        PartyDO party = BeanUtils.toBean(createReqVO, PartyDO.class);
        partyMapper.insert(party);

        // 返回
        return party.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateParty(PartySaveReqVO updateReqVO) {
        basicDataGuard.lockParty(updateReqVO.getId());
        basicDataGuard.validateOwner(updateReqVO.getOwnerUserId());
        // 校验存在
        validatePartyExists(updateReqVO.getId());
        // 更新
        PartyDO updateObj = BeanUtils.toBean(updateReqVO, PartyDO.class);
        partyMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteParty(Long id) {
        basicDataGuard.lockParty(id);
        basicDataGuard.assertPartyNotReferenced(id);
        // 校验存在
        validatePartyExists(id);
        // 删除
        partyMapper.deleteById(id);
    }


    private void validatePartyExists(Long id) {
        if (partyMapper.selectById(id) == null) {
            throw exception(PARTY_NOT_EXISTS);
        }
    }

    @Override
    public PartyDO getParty(Long id) {
        return partyMapper.selectById(id);
    }

    @Override
    public PageResult<PartyDO> getPartyPage(PartyPageReqVO pageReqVO) {
        return partyMapper.selectPage(pageReqVO);
    }

}
