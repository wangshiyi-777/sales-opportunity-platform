package com.company.sales.module.channel.service.qalog;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.qalog.vo.QaLogRespVO;
import com.company.sales.module.channel.controller.admin.qalog.vo.QaLogSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * 问答留痕（第 23 条）：记录老板问过的问题、答案与当时的数，便于之后对比。
 */
@Service
public class ChannelQaLogService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<QaLogRespVO> list(String keyword, Integer limit) {
        businessGuard.requirePermission("channel:debt:query");
        StringBuilder sql = new StringBuilder("SELECT * FROM channel_qa_log WHERE tenant_id=? AND deleted=0");
        List<Object> args = new ArrayList<>(List.of(ChannelTenantContext.tenantId()));
        if (StrUtil.isNotBlank(keyword)) {
            sql.append(" AND (question LIKE ? OR answer LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
        }
        int size = limit == null ? 50 : Math.min(Math.max(limit, 1), 200);
        sql.append(" ORDER BY asked_time DESC, id DESC LIMIT ").append(size);
        List<QaLogRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            QaLogRespVO vo = new QaLogRespVO();
            vo.setId(((Number) row.get("id")).longValue());
            vo.setQuestion((String) row.get("question"));
            vo.setAnswer((String) row.get("answer"));
            Object snapshot = row.get("snapshot");
            vo.setSnapshot(snapshot == null ? null : snapshot.toString());
            vo.setAsker((String) row.get("asker"));
            Object asked = row.get("asked_time");
            vo.setAskedTime(asked instanceof Timestamp timestamp ? timestamp.toLocalDateTime()
                    : asked instanceof LocalDateTime time ? time : null);
            result.add(vo);
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(QaLogSaveReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        if (StrUtil.isBlank(request.getQuestion())) {
            throw exception(INVALID_CONFIGURATION);
        }
        String actor = businessGuard.actor().toString();
        LocalDateTime asked = request.getAskedTime() == null ? LocalDateTime.now() : request.getAskedTime();
        jdbcTemplate.update("INSERT INTO channel_qa_log(question, answer, snapshot, asker, asked_time, creator, updater, tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?)",
                StrUtil.maxLength(request.getQuestion().trim(), 990), StrUtil.trimToNull(request.getAnswer()),
                StrUtil.trimToNull(request.getSnapshot()), StrUtil.maxLength(StrUtil.blankToDefault(StrUtil.trimToNull(request.getAsker()), actor), 60),
                Timestamp.valueOf(asked), actor, actor, ChannelTenantContext.tenantId());
        return jdbcTemplate.queryForObject("SELECT MAX(id) FROM channel_qa_log WHERE tenant_id=?", Long.class, ChannelTenantContext.tenantId());
    }
}
