package br.com.vinicius.orchestrator.domain;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ArchitectureTest {
    @Test void springAiCompatibilityWithoutProvider() {
        assertTrue(org.springframework.ai.chat.model.ChatModel.class.isInterface());
        assertNotNull(org.springframework.ai.chat.prompt.Prompt.class);
    }
    @Test void domainHasNoInfrastructureDependencies() throws Exception {
        try(var files=Files.walk(Path.of("src/main/java/br/com/vinicius/orchestrator/domain"))) {
            for(var path:files.filter(p->p.toString().endsWith(".java")).toList()) {
                var s=Files.readString(path);
                assertFalse(s.contains("import org.springframework"));
                assertFalse(s.contains("import java.sql"));
                assertFalse(s.contains("import java.net"));
                assertFalse(s.contains("ProcessBuilder"));
            }
        }
    }
}
