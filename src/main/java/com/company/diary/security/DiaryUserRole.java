package com.company.diary.security;

import com.company.diary.entity.Block;
import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.MoodCheckIn;
import com.company.diary.entity.Entry;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.SecretText;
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

    @EntityPolicy(entityClass = Entry.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = Entry.class, attributes = "*", action = EntityAttributePolicyAction.MODIFY)
    void entry();

    @EntityPolicy(entityClass = Block.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = Block.class, attributes = "*", action = EntityAttributePolicyAction.MODIFY)
    void block();

    @EntityPolicy(entityClass = SecretText.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = SecretText.class, attributes = "*", action = EntityAttributePolicyAction.MODIFY)
    void secretText();

    @EntityPolicy(entityClass = PracticeTemplate.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = PracticeTemplate.class, attributes = "*",
            action = EntityAttributePolicyAction.MODIFY)
    void practiceTemplate();

    @EntityPolicy(entityClass = PracticeColumn.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = PracticeColumn.class, attributes = "*",
            action = EntityAttributePolicyAction.MODIFY)
    void practiceColumn();

    @EntityPolicy(entityClass = MoodCheckIn.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = MoodCheckIn.class, attributes = "*",
            action = EntityAttributePolicyAction.MODIFY)
    void moodCheckIn();

    @EntityPolicy(entityClass = EmotionTag.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = EmotionTag.class, attributes = "*",
            action = EntityAttributePolicyAction.MODIFY)
    void emotionTag();

    @ViewPolicy(viewIds = {"Entry.list", "Entry.detail", "PracticeTemplate.library", "PracticeTemplate.detail",
            "MoodCheckIn.list", "Settings"})
    @MenuPolicy(menuIds = {"Entry.list", "PracticeTemplate.library", "MoodCheckIn.list", "Settings"})
    void views();
}
