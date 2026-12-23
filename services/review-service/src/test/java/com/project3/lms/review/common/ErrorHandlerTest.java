package com.project3.lms.review.common;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

class ErrorHandlerTest {

    @RestController
    static class Faulty {
        @GetMapping("/crash")
        void crash() {
            throw new IllegalStateException("jdbc password is hunter2");
        }
    }

    @RestController
    static class Contested {
        @GetMapping("/contested/{id}")
        void contested(@PathVariable long id) {
            throw new OptimisticLockingFailureException("version " + id);
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new Faulty(), new Contested()).setControllerAdvice(new ErrorHandler()).build();

    @Test
    void anUnexpectedErrorDoesNotLeakDetails() throws Exception {
        mvc.perform(get("/crash"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("hunter2"))));
    }

    @Test
    void aChangeThatLostTheRaceIsAConflict() throws Exception {
        mvc.perform(get("/contested/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CHANGED_BY_SOMEONE_ELSE"));
    }

    @Test
    void anIdThatIsNotANumberIsABadRequest() throws Exception {
        mvc.perform(get("/contested/abc")).andExpect(status().isBadRequest());
    }

    @Test
    void springsOwnErrorsKeepTheirStatus() throws Exception {
        mvc.perform(post("/crash"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }
}
