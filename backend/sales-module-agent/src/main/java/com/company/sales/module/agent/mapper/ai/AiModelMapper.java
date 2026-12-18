package com.company.sales.module.agent.mapper.ai;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.company.sales.module.agent.entity.ai.AiModel;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AiModelMapper extends BaseMapper<AiModel> {

		/** 按模型标识取第一条启用的文本对话模型（排序与后台列表一致：sort 升序、id 升序） */
		@Select("""
						SELECT *
						FROM afv_ai_model
						WHERE code = #{code}
							AND model_type = 1
							AND status = 1
							AND deleted = 0
						ORDER BY sort ASC, id ASC
						LIMIT 1
						""")
		AiModel getEnabledChatByCode(@Param("code") String code);

		@Update("""
						UPDATE afv_ai_model
						SET deleted = 1,
								deleted_id = id,
								update_time = NOW()
						WHERE id = #{id}
							AND deleted = 0
						""")
		int softDeleteById(@Param("id") Long id);
}
