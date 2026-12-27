package com.backfill.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backfill.support.IntegrationTest;
import org.junit.jupiter.api.Test;

class SpaConfigTest extends IntegrationTest {

    @Test
    void clientSideRoutesReturnTheApplication() throws Exception {
        mvc.perform(get("/randevularim"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("app-root")));
    }

    @Test
    void browsersAlwaysGetTheCurrentIndex() throws Exception {
        mvc.perform(get("/giris").header("If-Modified-Since", "Fri, 01 Jan 2100 00:00:00 GMT"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Last-Modified"))
                .andExpect(header().string("Cache-Control", "no-cache"));
    }

    @Test
    void unknownFilesAndApiPathsAreNotFound() throws Exception {
        mvc.perform(get("/missing.png")).andExpect(status().isNotFound());
        mvc.perform(get("/api/missing").with(tokens.as(data.patient("ayse"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
