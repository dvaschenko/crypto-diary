package com.company.diary.practice;

import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import io.jmix.core.FetchPlan;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class BuiltInPracticesTest {

    @Autowired
    UnconstrainedDataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;

    private PracticeTemplate builtIn(String code) {
        return authenticator.withSystem(() -> dataManager.load(PracticeTemplate.class)
                .query("e.code = ?1 and e.builtIn = true", code)
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE))
                .one());
    }

    @Test
    void warmupIs30RowsWithThreeColumns() {
        PracticeTemplate warmup = builtIn("warmup");
        assertThat(warmup.getRowCount()).isEqualTo(30);
        assertThat(warmup.getOwner()).isNull();
        assertThat(warmup.getColumns()).extracting(PracticeColumn::getCode)
                .containsExactly("warmup.want", "warmup.become", "warmup.try");
    }

    @Test
    void allFourBuiltInsExist() {
        assertThat(builtIn("morning-pages").getRowCount()).isNull();
        assertThat(builtIn("gratitude").getRowCount()).isEqualTo(3);
        assertThat(builtIn("life-wheel").getRowCount()).isEqualTo(8);
        assertThat(builtIn("life-wheel").getColumns()).hasSize(3);
    }
}
