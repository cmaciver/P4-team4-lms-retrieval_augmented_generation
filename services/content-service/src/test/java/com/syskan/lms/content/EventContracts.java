package com.syskan.lms.content;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion.VersionFlag;
import com.networknt.schema.ValidationMessage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Checks a message we send against its schema in contracts/events (repo root), the same way
 * course-catalog-service does. If the code and the contract drift apart, the build fails.
 */
public final class EventContracts {

    public static final Path ROOT = Path.of("../../contracts/events").toAbsolutePath().normalize();
    private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(VersionFlag.V202012);

    private EventContracts() {
    }

    /** Validates a whole envelope; the schema file is picked by its eventType. */
    public static void check(JsonNode envelope) {
        String type = envelope.get("eventType").asText();
        Path file = find(type);
        JsonSchema schema = FACTORY.getSchema(file.toUri());
        Set<ValidationMessage> problems = schema.validate(envelope);
        assertThat(problems).as(type + " breaks " + ROOT.relativize(file)).isEmpty();
    }

    /** Event types with a schema in the given folder, e.g. "progress". */
    public static List<String> typesIn(String folder) {
        try (Stream<Path> files = Files.list(ROOT.resolve(folder))) {
            return files.map(f -> f.getFileName().toString().replace(".v1.schema.json", "")).sorted().toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Path find(String type) {
        try (Stream<Path> files = Files.walk(ROOT)) {
            return files.filter(f -> f.getFileName().toString().equals(type + ".v1.schema.json")).findFirst()
                    .orElseThrow(() -> new AssertionError("no schema for " + type + " in " + ROOT));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
