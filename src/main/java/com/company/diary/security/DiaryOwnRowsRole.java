package com.company.diary.security;

import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import io.jmix.security.model.RowLevelBiPredicate;
import io.jmix.security.model.RowLevelPolicyAction;
import io.jmix.security.role.annotation.JpqlRowLevelPolicy;
import io.jmix.security.role.annotation.PredicateRowLevelPolicy;
import io.jmix.security.role.annotation.RowLevelRole;
import org.springframework.context.ApplicationContext;

@RowLevelRole(name = "Diary: own rows only", code = DiaryOwnRowsRole.CODE)
public interface DiaryOwnRowsRole {

    String CODE = "diary-own-rows";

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
}
