package gsu.cloudstorage.client.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NodeNameRulesTest {

    @Test
    void acceptsNormalNames() {
        assertThat(NodeNameRules.check("Отчёт 2026.pdf")).isNull();
        assertThat(NodeNameRules.check(".gitignore")).isNull();
    }

    @Test
    void rejectsSameCharactersAsServer() {
        for (String bad : new String[]{"a/b", "a\\b", "a:b", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b"}) {
            assertThat(NodeNameRules.check(bad)).as(bad).isNotNull();
        }
    }

    @Test
    void rejectsDotsBlankAndTooLong() {
        assertThat(NodeNameRules.check(".")).isNotNull();
        assertThat(NodeNameRules.check("..")).isNotNull();
        assertThat(NodeNameRules.check("   ")).isNotNull();
        assertThat(NodeNameRules.check("x".repeat(256))).isNotNull();
    }
}