package com.company.diary.security;

import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.SealedDocument;
import io.jmix.security.model.RowLevelBiPredicate;
import io.jmix.security.model.RowLevelPolicyAction;
import io.jmix.security.role.annotation.JpqlRowLevelPolicy;
import io.jmix.security.role.annotation.PredicateRowLevelPolicy;
import io.jmix.security.role.annotation.RowLevelRole;
import org.springframework.context.ApplicationContext;

@RowLevelRole(name = "Diary: own rows only", code = DiaryOwnRowsRole.CODE)
public interface DiaryOwnRowsRole {

    String CODE = "diary-own-rows";

    @JpqlRowLevelPolicy(entityClass = SealedDocument.class, where = "{E}.owner.id = :current_user_id")
    void documentRead();

    @PredicateRowLevelPolicy(entityClass = SealedDocument.class,
            actions = {RowLevelPolicyAction.CREATE, RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
    default RowLevelBiPredicate<SealedDocument, ApplicationContext> documentWrite() {
        return (document, context) -> context.getBean(DiaryOwnership.class).canWrite(document);
    }

    /** Open templates: built-in ones, shared copies, own shared copies. */
    @JpqlRowLevelPolicy(entityClass = PracticeTemplate.class,
            where = "({E}.builtIn = true or {E}.shared = true or {E}.owner.id = :current_user_id)")
    void templateRead();

    @JpqlRowLevelPolicy(entityClass = PracticeColumn.class,
            where = "({E}.template.builtIn = true or {E}.template.shared = true"
                    + " or {E}.template.owner.id = :current_user_id)")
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
}
