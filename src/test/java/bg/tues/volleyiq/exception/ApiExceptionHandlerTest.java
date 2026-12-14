package bg.tues.volleyiq.exception;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Every kind of error gives the same JSON shape: status, error, message and details, without a stack trace.
 * A small controller that only exists in this test throws each exception.
 */
@WebMvcTest(ApiExceptionHandlerTest.ThrowingController.class)
@Import(ApiExceptionHandlerTest.ThrowingController.class)
class ApiExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void notFoundIs404() throws Exception {
        mockMvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Отбор с ID 5 не съществува."))
                .andExpect(jsonPath("$.details", hasSize(0)))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void brokenBusinessRuleIs400() throws Exception {
        mockMvc.perform(get("/test/business-rule"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Правилото е нарушено."));
    }

    @Test
    void invalidStateIs409() throws Exception {
        mockMvc.perform(get("/test/invalid-state"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Мачът е приключен."));
    }

    @Test
    void databaseConstraintIs409WithoutSqlDetails() throws Exception {
        mockMvc.perform(get("/test/database"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Данните противоречат на записаното в базата."));
    }

    @Test
    void unexpectedErrorIs500WithoutInternalDetails() throws Exception {
        mockMvc.perform(get("/test/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("Неочаквана грешка в сървъра."))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void wrongParameterTypeIs400() throws Exception {
        mockMvc.perform(get("/test/number").param("value", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Невалидна стойност на параметъра 'value'."));
    }

    @Test
    void missingParameterIs400() throws Exception {
        mockMvc.perform(get("/test/number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Липсва параметърът 'value'."));
    }

    @Test
    void unsupportedMethodIs405() throws Exception {
        mockMvc.perform(post("/test/number"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.message").value("Методът не се поддържа за този адрес."));
    }

    @RestController
    static class ThrowingController {

        @GetMapping("/test/not-found")
        void notFound() {
            throw new NotFoundException("Отбор", 5L);
        }

        @GetMapping("/test/business-rule")
        void businessRule() {
            throw new BusinessRuleException("Правилото е нарушено.");
        }

        @GetMapping("/test/invalid-state")
        void invalidState() {
            throw new InvalidStateException("Мачът е приключен.");
        }

        @GetMapping("/test/database")
        void database() {
            throw new DataIntegrityViolationException("duplicate key value violates unique constraint");
        }

        @GetMapping("/test/unexpected")
        void unexpected() {
            throw new IllegalStateException("internal detail that must not leak");
        }

        @GetMapping("/test/number")
        int number(@RequestParam int value) {
            return value;
        }
    }
}
