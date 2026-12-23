package com.syskan.lms.content.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;

import com.fasterxml.jackson.databind.JsonNode;
import com.syskan.lms.content.TestEvents;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * The API description the service publishes. Also writes it to target/openapi.json, which is what
 * goes into contracts/openapi/content/openapi.json.
 */
class OpenApiDocTests extends ApiTest {

    @Test
    void describesEveryEndpoint() throws Exception {
        String body = call(GET, "/v3/api-docs", null, null).andReturn().getResponse().getContentAsString();
        JsonNode doc = TestEvents.MAPPER.readTree(body);

        int operations = 0;
        for (JsonNode path : doc.get("paths")) {
            operations += path.size();
        }
        assertThat(operations).isEqualTo(21);
        Files.writeString(Path.of("target", "openapi.json"),
                TestEvents.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(doc));
    }
}
