package com.company.diary.security;

import com.company.diary.entity.Block;
import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.MoodCheckIn;
import com.company.diary.entity.Entry;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import io.jmix.security.model.RowLevelBiPredicate;
import io.jmix.security.model.RowLevelPolicyAction;
import io.jmix.security.role.annotation.JpqlRowLevelPolicy;
import io.jmix.security.role.annotation.PredicateRowLevelPolicy;
import io.jmix.security.role.annotation.RowLevelRole;
import org.springframework.context.ApplicationContext;

@RowLevelRole(name = "Diary: own rows only", code = DiaryOwnRowsRole.CODE)
public interface DiaryOwnRowsRole {

    String CODE = "diary-own-rows";

    /** Built-in, shared, own, or used in one of my entries (so my answers keep their columns). */
    String TEMPLATE_VISIBLE = "({E}.builtIn = true or {E}.shared = true or {E}.owner.id = :current_user_id"
            + " or {E}.id in (select x.template.id from Entry x where x.owner.id = :current_user_id))";

    @JpqlRowLevelPolicy(entityClass = Entry.class, where = "{E}.owner.id = :current_user_id")
    void entry();

    @JpqlRowLevelPolicy(entityClass = Block.class, where = "{E}.entry.owner.id = :current_user_id")
    void block();

    @PredicateRowLevelPolicy(entityClass = Entry.class,
            actions = {RowLevelPolicyAction.CREATE, RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
    default RowLevelBiPredicate<Entry, ApplicationContext> entryWrite() {
        return (entry, context) -> context.getBean(DiaryOwnership.class).canWrite(entry);
    }

    @PredicateRowLevelPolicy(entityClass = Block.class,
            actions = {RowLevelPolicyAction.CREATE, RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
    default RowLevelBiPredicate<Block, ApplicationContext> blockWrite() {
        return (block, context) -> context.getBean(DiaryOwnership.class).canWrite(block);
    }

    @JpqlRowLevelPolicy(entityClass = PracticeTemplate.class, where = TEMPLATE_VISIBLE)
    void templateRead();

    @JpqlRowLevelPolicy(entityClass = PracticeColumn.class,
            where = "({E}.template.builtIn = true or {E}.template.shared = true"
                    + " or {E}.template.owner.id = :current_user_id"
                    + " or {E}.template.id in (select x.template.id from Entry x"
                    + " where x.owner.id = :current_user_id))")
    void columnRead();

    @PredicateRowLevelPolicy(entityClass = PracticeTemplate.class,
            actions = {RowLevelPolicyAction.CREATE, RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
    default RowLevelBiPredicate<PracticeTemplate, ApplicationContext> templateWrite() {
        return (template, context) -> context.getBean(DiaryOwnership.class).canWrite(template);
    }

    @PredicateRowLevelPolicy(entityClass = PracticeColumn.class,
            actions = {RowLevelPolicyAction.CREATE, RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
    default RowLevelBiPredicate<PracticeColumn, ApplicationContext> columnWrite() {
        return (column, context) -> context.getBean(DiaryOwnership.class).canWrite(column);
    }

    @JpqlRowLevelPolicy(entityClass = MoodCheckIn.class, where = "{E}.owner.id = :current_user_id")
    void moodCheckIn();

    @JpqlRowLevelPolicy(entityClass = EmotionTag.class,
            where = "({E}.owner is null or {E}.owner.id = :current_user_id)")
    void emotionTag();

    @PredicateRowLevelPolicy(entityClass = MoodCheckIn.class,
            actions = {RowLevelPolicyAction.CREATE, RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
    default RowLevelBiPredicate<MoodCheckIn, ApplicationContext> moodCheckInWrite() {
        return (checkIn, context) -> context.getBean(DiaryOwnership.class).canWrite(checkIn);
    }

    @PredicateRowLevelPolicy(entityClass = EmotionTag.class,
            actions = {RowLevelPolicyAction.CREATE, RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
    default RowLevelBiPredicate<EmotionTag, ApplicationContext> emotionTagWrite() {
        return (tag, context) -> context.getBean(DiaryOwnership.class).canWrite(tag);
    }
}
