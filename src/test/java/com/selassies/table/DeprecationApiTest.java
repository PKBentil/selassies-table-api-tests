package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
// Once is enough: both tests change data, but neither depends on what the other leaves behind.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DeprecationApiTest {

    private static final String BODY = """
            {"tableId":3,"date":"2026-12-24","time":"19:30","partySize":3,
             "guestName":"Yaa Boateng","phone":"0209988776"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void theOriginalCreatePointsToItsReplacement() throws Exception {
        mockMvc.perform(post("/api/reservations").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Deprecation", "@1797465600"))
                .andExpect(header().string("Sunset", "Wed, 30 Jun 2027 23:59:59 GMT"))
                .andExpect(header().string("Link", "</api/tables/3/reservations>; rel=\"successor-version\""));
    }

    @Test
    void theOtherOriginalRoutesAreNotDeprecated() throws Exception {
        mockMvc.perform(get("/api/reservations/1")).andExpect(header().doesNotExist("Deprecation"));
        mockMvc.perform(put("/api/reservations/1").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(header().doesNotExist("Deprecation"));
    }
}
