package com.company.sales.module.agent.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.company.sales.framework.mybatis.core.handler.DefaultDBFieldHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Agent 模块的元字段填充器（类型无关）。
 *
 * <p>移植自 manju 的实体（BaseEntity 或自定义字段）普遍用
 * {@code @TableField(fill = INSERT/INSERT_UPDATE)} 声明 createTime/updateTime，
 * 但 渠道商机管理平台 的 {@link DefaultDBFieldHandler} 只处理 {@code BaseDO}，导致插入报
 * “create_time cannot be null”。这里继承它并补充：只要实体存在对应属性就按字段名填充，
 * 不依赖具体基类。标记 {@code @Primary} 让 MyBatis-Plus 采用。
 */
@Primary
@Component
public class AgentMetaObjectHandler extends DefaultDBFieldHandler {

    @Override
    public void insertFill(MetaObject metaObject) {
        super.insertFill(metaObject);
        if (metaObject == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        fillIfNull(metaObject, "createTime", now);
        fillIfNull(metaObject, "updateTime", now);
        if (metaObject.hasSetter("deleted") && Objects.isNull(getFieldValByName("deleted", metaObject))) {
            setFieldValByName("deleted", Boolean.FALSE, metaObject);
        }
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        super.updateFill(metaObject);
        if (metaObject == null) {
            return;
        }
        fillIfNull(metaObject, "updateTime", LocalDateTime.now());
    }

    private void fillIfNull(MetaObject metaObject, String field, Object value) {
        if (!metaObject.hasSetter(field)) {
            return;
        }
        if (Objects.isNull(getFieldValByName(field, metaObject))) {
            setFieldValByName(field, value, metaObject);
        }
    }
}