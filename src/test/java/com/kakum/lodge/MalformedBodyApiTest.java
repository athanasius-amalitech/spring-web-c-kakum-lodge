package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class MalformedBodyApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void aWrongTypeNamesTheField() throws Exception {
        mockMvc.perform(patch("/api/bookings/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guests\":\"three\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed request body"))
                .andExpect(jsonPath("$.fields.guests").value("has an invalid value"));

        mockMvc.perform(get("/api/bookings/1")).andExpect(jsonPath("$.guests").value(3));
    }

    @Test
    void anImpossibleDateNamesTheField() throws Exception {
        mockMvc.perform(post("/api/cabins/2/bookings").header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2027-13-01","checkOut":"2027-02-03","guests":2,
                                 "guestName":"Ama Mensah","phone":"0241112233"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.checkIn").value("has an invalid value"));
    }

    @Test
    void brokenJsonIsABadRequestInTheUsualErrorShape() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cabinId\":3,"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed request body"))
                .andExpect(jsonPath("$.fields").isEmpty());
    }
}
