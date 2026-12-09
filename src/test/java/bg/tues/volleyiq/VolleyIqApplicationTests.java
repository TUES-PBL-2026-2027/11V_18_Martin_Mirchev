package bg.tues.volleyiq;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Starts the whole application against a Testcontainers PostgreSQL (requires Docker). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class VolleyIqApplicationTests {

    @Test
    void contextLoads() {
    }
}
