package com.connectly.common.exception;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Exercise real MVC validation and exception dispatch without shipping failure routes.
@WebMvcTest(GlobalExceptionHandlerTest.TestController.class)
@Import(GlobalExceptionHandlerTest.TestController.class)
class GlobalExceptionHandlerTest {

    private final MockMvc mockMvc;

    @Autowired
    GlobalExceptionHandlerTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void invalidBodyReturnsBadRequest() throws Exception {
        ResultActions result = mockMvc.perform(post("/test/input")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}"));
        assertError(result, 400, "Bad Request", "Request validation failed.", "/test/input");
    }

    @Test
    void missingResourceReturnsNotFound() throws Exception {
        ResultActions result = mockMvc.perform(get("/test/missing"));
        assertError(result, 404, "Not Found", "Resource not found.", "/test/missing");
    }

    @Test
    void unexpectedFailureHidesDiagnosticsAndQueryString() throws Exception {
        ResultActions result = mockMvc.perform(get("/test/failure?token=private-query"));
        assertError(result, 500, "Internal Server Error", "An unexpected error occurred.", "/test/failure");
        result.andExpect(content().string(not(containsString("IllegalStateException"))))
                .andExpect(content().string(not(containsString("private-query"))));
    }

    @Test
    void unsupportedMethodPreservesMvcStatusAndHeaders() throws Exception {
        mockMvc.perform(post("/test/missing"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")));
    }

    private void assertError(ResultActions result, int code, String reason, String message, String path)
            throws Exception {
        result.andExpect(status().is(code))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(code))
                .andExpect(jsonPath("$.error").value(reason))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(content().string(not(containsString("private-detail"))));
    }

    @RestController
    static class TestController {
        record Input(@NotBlank String name) {}

        @PostMapping("/test/input")
        void input(@Valid @RequestBody Input input) {}

        @GetMapping("/test/missing")
        void missing() {
            throw new ResourceNotFoundException("private-detail");
        }

        @GetMapping("/test/failure")
        void failure() {
            throw new IllegalStateException("private-detail");
        }
    }
}
