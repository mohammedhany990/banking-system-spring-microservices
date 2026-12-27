package com.bankingsystem.transaction.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class TransactionFailureAdviceTest {

    private MockMvc mvc;

    @RestController
    @RequestMapping("/api/v1/things")
    static class ThingsController {

        @GetMapping
        String list(@RequestParam("name") String name) {
            return name;
        }

        @GetMapping("/{id}")
        String one(@PathVariable Long id) {
            return id.toString();
        }

        @PostMapping
        String create(@RequestBody java.util.Map<String, String> body) {
            return body.toString();
        }
    }

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ThingsController())
                .setControllerAdvice(new TransactionFailureAdvice(new SimpleMeterRegistry()))
                .addDispatcherServletCustomizer(servlet -> servlet.setThrowExceptionIfNoHandlerFound(true))
                .build();
    }

    @Test
    void aWrongVerbIsRefusedAsMethodNotAllowed() throws Exception {
        mvc.perform(delete("/api/v1/things"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void anIdThatIsNotANumberIsRefusedAsInvalid() throws Exception {
        mvc.perform(get("/api/v1/things/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("PARAMETER_INVALID"));
    }

    @Test
    void aMissingRequiredParameterIsRefusedAsMissing() throws Exception {
        mvc.perform(get("/api/v1/things"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("PARAMETER_MISSING"));
    }

    @Test
    void anAddressWithNoHandlerIsRefusedAsNotFound() throws Exception {
        mvc.perform(get("/api/v1/nothing-here"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ENDPOINT_NOT_FOUND"));
    }

    @Test
    void aBodyThatCannotBeReadIsRefusedAsMalformed() throws Exception {
        mvc.perform(post("/api/v1/things")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }
}
