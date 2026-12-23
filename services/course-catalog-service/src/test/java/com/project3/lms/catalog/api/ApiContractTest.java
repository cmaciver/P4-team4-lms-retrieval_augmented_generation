package com.project3.lms.catalog.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import com.project3.lms.catalog.ServiceTest;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Compares the API with contracts/openapi/catalog. */
class ApiContractTest extends ServiceTest {

    private static final Path BASELINE = Path.of("../../contracts/openapi/catalog/openapi.json");
    private static final ObjectMapper JSON = com.fasterxml.jackson.databind.json.JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    @Test
    void theApiMatchesTheCommittedContract() throws Exception {
        String body = get("/v3/api-docs", null)
                .andReturn().getResponse().getContentAsString();
        String current = normalised(JSON.readTree(body));

        if (Boolean.getBoolean("contract.update")) {
            Files.createDirectories(BASELINE.getParent());
            Files.writeString(BASELINE, current);
        }

        assertThat(BASELINE).as("contracts/openapi/catalog/openapi.json is missing").exists();
        assertThat(current).as("The API changed. If that was on purpose, regenerate it with -Dcontract.update=true")
                .isEqualTo(Files.readString(BASELINE).replace("\r\n", "\n")); // Git on Windows may check it out with CRLF
    }

    private static String normalised(JsonNode api) throws Exception {
        // Jackson indents with the OS line ending, so Windows gives CRLF
        return (JSON.writeValueAsString(JSON.treeToValue(api, Object.class)) + "\n").replace("\r\n", "\n");
    }
}
