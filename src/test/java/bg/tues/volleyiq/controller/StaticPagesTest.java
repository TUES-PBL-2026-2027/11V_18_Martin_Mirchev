package bg.tues.volleyiq.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spring Boot serves the frontend from src/main/resources/static; no database needed. */
@WebMvcTest(HealthController.class)
class StaticPagesTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rootShowsTheMatchesPage() throws Exception {
        mockMvc.perform(get("/")).andExpect(forwardedUrl("index.html"));
    }

    @Test
    void servesPagesScriptsAndStyles() throws Exception {
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("js/matches.js")));
        mockMvc.perform(get("/js/api.js")).andExpect(status().isOk());
        mockMvc.perform(get("/js/matches.js")).andExpect(status().isOk());
        mockMvc.perform(get("/teams.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("js/teams.js")));
        mockMvc.perform(get("/js/teams.js")).andExpect(status().isOk());
        mockMvc.perform(get("/css/styles.css")).andExpect(status().isOk());
    }
}
