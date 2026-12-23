package com.project3.lms.catalog.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Stream;

import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion.VersionFlag;
import com.networknt.schema.ValidationMessage;
import com.project3.lms.catalog.infrastructure.messaging.KafkaProbe.Received;

/** Checks events against contracts/events schemas. */
public final class EventContracts {

    private static final Path ROOT = Path.of("../../contracts/events").toAbsolutePath().normalize();
    private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(VersionFlag.V202012);

    private EventContracts() {
    }

    public static void check(Received event) {
        Path file = find(event.type());
        JsonSchema schema = FACTORY.getSchema(file.toUri());
        Set<ValidationMessage> problems = schema.validate(event.event());
        assertThat(problems).as(event.type() + " breaks " + ROOT.relativize(file)).isEmpty();
    }

    private static Path find(String type) {
        try (Stream<Path> files = Files.walk(ROOT)) {
            return files.filter(f -> f.getFileName().toString().equals(type + ".v1.schema.json")).findFirst()
                    .orElseThrow(() -> new AssertionError("no schema for " + type));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
