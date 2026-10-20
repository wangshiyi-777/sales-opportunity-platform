package com.company.sales.module.system.api.dept;

import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.module.system.api.dept.dto.PostRespDTO;
import com.company.sales.module.system.dal.dataobject.dept.PostDO;
import com.company.sales.module.system.service.dept.PostService;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.Collection;
import java.util.List;

/**
 * 岗位 API 实现类
 *
 * @author 渠道商机管理平台
 */
@Service
public class PostApiImpl implements PostApi {

    @Resource
    private PostService postService;

    @Override
    public void validPostList(Collection<Long> ids) {
        postService.validatePostList(ids);
    }

    @Override
    public List<PostRespDTO> getPostList(Collection<Long> ids) {
        List<PostDO> list = postService.getPostList(ids);
        return BeanUtils.toBean(list, PostRespDTO.class);
    }

}
