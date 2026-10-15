package com.company.sales.module.channel.service.importexcel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 一次导入过程中实际写入的变化（只在真正导入时记录，预览不记）。按执行顺序保存，撤回时倒序恢复。
 */
public final class ImportJournal {

    private static final ThreadLocal<ImportJournal> CURRENT = new ThreadLocal<>();

    final List<Change> changes = new ArrayList<>();
    /** 当前处理的行，用于给变化带上商机与识别键 */
    Long opportunityId;
    String importKey;

    public static class Change {
        public int seq;
        public Long opportunityId;
        public String importKey;
        public String type;
        public String targetType;
        public Long targetId;
        public Map<String, Object> before;
        public Map<String, Object> after;
        public String message;
    }

    static ImportJournal start() {
        ImportJournal journal = new ImportJournal();
        CURRENT.set(journal);
        return journal;
    }

    static void stop() {
        CURRENT.remove();
    }

    /** 记录一项变化；没有在导入中（如预览）时忽略 */
    static void add(String type, String targetType, Long targetId, Map<String, Object> before, Map<String, Object> after, String message) {
        ImportJournal journal = CURRENT.get();
        if (journal == null) {
            return;
        }
        Change change = new Change();
        change.seq = journal.changes.size() + 1;
        change.opportunityId = journal.opportunityId;
        change.importKey = journal.importKey;
        change.type = type;
        change.targetType = targetType;
        change.targetId = targetId;
        change.before = before;
        change.after = after;
        change.message = message;
        journal.changes.add(change);
    }

    static void row(Long opportunityId, String importKey) {
        ImportJournal journal = CURRENT.get();
        if (journal != null) {
            journal.opportunityId = opportunityId;
            journal.importKey = importKey;
        }
    }

    /** 本行一旦失败回滚，丢弃这一行记下的变化 */
    static int mark() {
        ImportJournal journal = CURRENT.get();
        return journal == null ? 0 : journal.changes.size();
    }

    static void rollbackTo(int mark) {
        ImportJournal journal = CURRENT.get();
        if (journal != null) {
            while (journal.changes.size() > mark) {
                journal.changes.remove(journal.changes.size() - 1);
            }
        }
    }
}
