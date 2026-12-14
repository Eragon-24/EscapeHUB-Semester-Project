package com.escapehub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.info.GitProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class BuildMetadataTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private BuildProperties buildProperties;

    @Autowired
    private GitProperties gitProperties;

    @Test
    void shouldExposeBuildVersionAndGitCommitOnPublicInfoEndpoint() throws Exception {
        assertFalse(buildProperties.getVersion().isBlank());
        assertReleaseVersionMatchesTag();
        String commitId = gitProperties.get("commit.id.full");
        assertNotNull(commitId, "Full Git commit ID should be available in build metadata");
        assertFalse(commitId.isBlank());

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.build.version").value(buildProperties.getVersion()))
                .andExpect(jsonPath("$.git.commit.id.full").value(commitId));
    }

    private void assertReleaseVersionMatchesTag() {
        if ("tag".equals(System.getenv("GITHUB_REF_TYPE"))) {
            String tagName = System.getenv("GITHUB_REF_NAME");
            assertNotNull(tagName, "Release tag name should be available in the build environment");
            assertTrue(tagName.matches("v\\d+\\.\\d+\\.\\d+"), "Release tag should use vMAJOR.MINOR.PATCH");
            assertEquals(tagName.substring(1), buildProperties.getVersion(),
                    "Build version should match the release tag without its v prefix");
        }
    }
}