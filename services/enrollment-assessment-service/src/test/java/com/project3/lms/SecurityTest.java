package com.project3.lms;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecurityTest extends ServiceTest {

    @Test
    void everythingButHealthNeedsAValidToken() throws Exception {
        get(null, "/enrollments").andExpect(status().isUnauthorized());
        get(TestTokens.expired(LENA_ID), "/enrollments").andExpect(status().isUnauthorized());
        get(TestTokens.signedBySomeoneElse(LENA_ID), "/enrollments").andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void prometheusCanScrapeWithoutAToken() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/actuator/prometheus")).andExpect(status().is(not(401)));
    }

    @Test
    void mistakesInTheUrlAreNotServerErrors() throws Exception {
        get(LENA, "/nope").andExpect(status().isNotFound());
        call("DELETE", LENA, "/enrollments", null).andExpect(status().isMethodNotAllowed());
        get(LENA, "/enrollments/abc").andExpect(status().isBadRequest());
    }
}
