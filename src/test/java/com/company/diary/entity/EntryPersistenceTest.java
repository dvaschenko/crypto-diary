package com.company.diary.entity;

import com.company.diary.test_support.AuthenticatedAsAdmin;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.Id;
import io.jmix.core.security.CurrentAuthentication;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ExtendWith(AuthenticatedAsAdmin.class)
@ActiveProfiles("test")
class EntryPersistenceTest {

    @Autowired
    DataManager dataManager;
    @Autowired
    CurrentAuthentication currentAuthentication;

    Entry saved;

    @Test
    void savesEntryWithOrderedBlocks() {
        Entry entry = dataManager.create(Entry.class);
        entry.setOwner((User) currentAuthentication.getUser());
        entry.setEntryDate(LocalDate.of(2026, 10, 12));
        entry.setTitle("Первая");
        entry.setKind(EntryKind.FREE);
        Block second = block(entry, 1, "второй");
        Block first = block(entry, 0, "первый");

        saved = dataManager.save(entry, second, first).get(entry);

        Entry loaded = dataManager.load(Entry.class).id(saved.getId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("blocks", FetchPlan.BASE))
                .one();
        assertThat(loaded.getBlocks()).extracting(b -> b.getContent().getPlain())
                .containsExactly("первый", "второй");
        assertThat(loaded.getBlocks().get(0).getContent().getLocked()).isFalse();
    }

    private Block block(Entry entry, int position, String text) {
        Block block = dataManager.create(Block.class);
        block.setEntry(entry);
        block.setPosition(position);
        block.setType(BlockType.PARAGRAPH);
        block.getContent().setPlain(text);
        return block;
    }

    @AfterEach
    void tearDown() {
        if (saved != null) {
            dataManager.remove(Id.of(saved));
        }
    }
}
