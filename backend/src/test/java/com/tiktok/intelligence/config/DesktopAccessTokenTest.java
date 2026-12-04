package com.tiktok.intelligence.config;

import com.tiktok.intelligence.service.storage.S3StorageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DesktopAccessTokenTest {
    // Generated per run, like the desktop shell does, so no credential-shaped literal lives in the repo.
    static final String TOKEN = java.util.UUID.randomUUID() + "-" + java.util.UUID.randomUUID();

    @DynamicPropertySource
    static void desktopToken(DynamicPropertyRegistry registry) {
        registry.add("application.desktop.access-token", () -> TOKEN);
    }

    @Autowired MockMvc mvc;
    @MockBean S3StorageService storage;

    @Test
    void requestsWithoutTheLaunchTokenAreRejected() throws Exception {
        mvc.perform(get("/api/v1/categories")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/categories").header(DesktopAccessTokenFilter.HEADER, TOKEN + "x"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/channels/ingest").header("Origin", "https://attacker.example"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/health")).andExpect(status().isUnauthorized());
    }

    @Test
    void requestsWithTheLaunchTokenReachTheApplication() throws Exception {
        mvc.perform(get("/api/v1/categories").header(DesktopAccessTokenFilter.HEADER, TOKEN))
                .andExpect(status().isOk());
        mvc.perform(get("/actuator/health").header(DesktopAccessTokenFilter.HEADER, TOKEN))
                .andExpect(status().isOk());
    }

    @Test
    void weakTokensAreRefusedAtStartup() {
        assertThatThrownBy(() -> new DesktopAccessTokenFilter("short")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DesktopAccessTokenFilter(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
