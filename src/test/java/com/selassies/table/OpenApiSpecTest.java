package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Keeps docs/openapi.yaml the same as what the running API publishes. The test only reads the
// committed file. When they differ it saves what the API now publishes to target/openapi.yaml;
// after a deliberate API change, review that file and copy it over docs/openapi.yaml.
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiSpecTest {

    private static final Path COMMITTED = Path.of("docs", "openapi.yaml");
    private static final Path GENERATED = Path.of("target", "openapi.yaml");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void committedSpecMatchesTheApi() throws Exception {
        String published = mockMvc.perform(get("/v3/api-docs.yaml"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        // Git may check the file out with Windows line endings.
        String committed = Files.readString(COMMITTED).replace("\r\n", "\n");
        String advice = committed.equals(published) ? "" : saveForReview(published);
        assertThat(committed).as("docs/openapi.yaml is out of date. %s", advice).isEqualTo(published);
    }

    // Only a convenience, so failing to save must not hide the real problem: the difference itself.
    private static String saveForReview(String published) {
        try {
            Files.createDirectories(GENERATED.getParent());
            Files.writeString(GENERATED, published);
            return "If the API change is deliberate, copy " + GENERATED + " over it";
        } catch (IOException e) {
            return "What the API now publishes could not be saved to " + GENERATED + ": " + e;
        }
    }
}
