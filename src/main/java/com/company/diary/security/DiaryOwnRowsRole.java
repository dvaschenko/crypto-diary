package com.company.diary.security;

import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import io.jmix.security.role.annotation.JpqlRowLevelPolicy;
import io.jmix.security.role.annotation.RowLevelRole;

@RowLevelRole(name = "Diary: own rows only", code = DiaryOwnRowsRole.CODE)
public interface DiaryOwnRowsRole {

    String CODE = "diary-own-rows";

    @JpqlRowLevelPolicy(entityClass = Entry.class, where = "{E}.owner.id = :current_user_id")
    void entry();

    @JpqlRowLevelPolicy(entityClass = Block.class, where = "{E}.entry.owner.id = :current_user_id")
    void block();
}
