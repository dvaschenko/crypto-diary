package com.company.diary.security;

import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.SealedDocument;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import io.jmix.security.model.EntityAttributePolicyAction;
import io.jmix.security.model.EntityPolicyAction;
import io.jmix.security.role.annotation.EntityAttributePolicy;
import io.jmix.security.role.annotation.EntityPolicy;
import io.jmix.security.role.annotation.ResourceRole;
import io.jmix.securityflowui.role.annotation.MenuPolicy;
import io.jmix.securityflowui.role.annotation.ViewPolicy;

@ResourceRole(name = "Diary: user", code = DiaryUserRole.CODE)
public interface DiaryUserRole {

    String CODE = "diary-user";

    @EntityPolicy(entityClass = PracticeTemplate.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = PracticeTemplate.class, attributes = "*",
            action = EntityAttributePolicyAction.MODIFY)
    void practiceTemplate();

    @EntityPolicy(entityClass = PracticeColumn.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = PracticeColumn.class, attributes = "*",
            action = EntityAttributePolicyAction.MODIFY)
    void practiceColumn();

    @EntityPolicy(entityClass = EmotionTag.class, actions = EntityPolicyAction.READ)
    @EntityAttributePolicy(entityClass = EmotionTag.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    void emotionTag();

    @EntityPolicy(entityClass = SealedDocument.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = SealedDocument.class, attributes = "*",
            action = EntityAttributePolicyAction.MODIFY)
    void sealedDocument();

    @ViewPolicy(viewIds = {"Welcome", "Entries", "EntryEditor", "Practices", "TemplateEditor", "Mood", "Settings"})
    @MenuPolicy(menuIds = {"Entries", "Practices", "Mood", "Settings"})
    void views();
}
