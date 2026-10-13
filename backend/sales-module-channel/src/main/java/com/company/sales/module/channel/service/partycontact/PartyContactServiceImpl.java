package com.company.sales.module.channel.service.partycontact;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.partycontact.vo.*;
import com.company.sales.module.channel.dal.dataobject.partycontact.PartyContactDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.partycontact.PartyContactMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 主体联系人 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class PartyContactServiceImpl implements PartyContactService {

    @Resource
    private PartyContactMapper partyContactMapper;

    @Resource
    private com.company.sales.module.channel.service.ChannelBasicDataGuard basicDataGuard;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPartyContact(PartyContactSaveReqVO createReqVO) {
        basicDataGuard.lockParty(createReqVO.getPartyId());
        createReqVO.setId(null);
        // 插入
        PartyContactDO partyContact = BeanUtils.toBean(createReqVO, PartyContactDO.class);
        partyContactMapper.insert(partyContact);

        // 返回
        return partyContact.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePartyContact(PartyContactSaveReqVO updateReqVO) {
        basicDataGuard.lockParty(updateReqVO.getPartyId());
        PartyContactDO existing = partyContactMapper.selectById(updateReqVO.getId());
        if (existing == null) {
            throw exception(PARTY_CONTACT_NOT_EXISTS);
        }
        if (!Objects.equals(existing.getPartyId(), updateReqVO.getPartyId())) {
            basicDataGuard.assertContactNotReferenced(existing.getId());
        }
        // 校验存在
        validatePartyContactExists(updateReqVO.getId());
        // 更新
        PartyContactDO updateObj = BeanUtils.toBean(updateReqVO, PartyContactDO.class);
        partyContactMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePartyContact(Long id) {
        basicDataGuard.assertContactNotReferenced(id);
        // 校验存在
        validatePartyContactExists(id);
        // 删除
        partyContactMapper.deleteById(id);
    }


    private void validatePartyContactExists(Long id) {
        if (partyContactMapper.selectById(id) == null) {
            throw exception(PARTY_CONTACT_NOT_EXISTS);
        }
    }

    @Override
    public PartyContactDO getPartyContact(Long id) {
        return partyContactMapper.selectById(id);
    }

    @Override
    public PageResult<PartyContactDO> getPartyContactPage(PartyContactPageReqVO pageReqVO) {
        return partyContactMapper.selectPage(pageReqVO);
    }

}
