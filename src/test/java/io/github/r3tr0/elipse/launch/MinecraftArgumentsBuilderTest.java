
package io.github.r3tr0.elipse.launch;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.r3tr0.elipse.auth.AuthenticationResult;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MinecraftArgumentsBuilderTest {

    private final MinecraftArgumentsBuilder builder =
            new MinecraftArgumentsBuilder();

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void shouldKeepQuotedPathsAsSingleArgument() throws Exception {
        String json = """
            {
              "id": "1.12.2",
              "type": "release",
              "assetIndex": {
                "id": "1.12"
              },
              "minecraftArguments": "--username ${auth_player_name} --gameDir \\"C:\\\\Minecraft Data\\\\.minecraft\\""
            }
            """;

        JsonNode versionDetails = mapper.readTree(json);

        AuthenticationResult authentication =
                new AuthenticationResult(
                        "Player",
                        UUID.randomUUID(),
                        "0",
                        "legacy",
                        false
                );

        List<String> arguments = builder.build(
                authentication,
                versionDetails,
                Path.of("C:/Minecraft Data/.minecraft"),
                Path.of("C:/Minecraft Data/.minecraft/assets")
        );

        assertEquals("--username", arguments.get(0));
        assertEquals("Player", arguments.get(1));
        assertEquals("--gameDir", arguments.get(2));
        assertEquals(
                "C:\\Minecraft Data\\.minecraft",
                arguments.get(3)
        );
    }

    @Test
    void shouldPreserveSpacesInUnquotedGameDirectoryVariable() throws Exception {
        String json = """
                {
                  "id": "1.12.2",
                  "type": "release",
                  "assetIndex": {
                    "id": "1.12"
                  },
                  "minecraftArguments": "--username ${auth_player_name} --gameDir ${game_directory}"
                }
                """;

        JsonNode versionDetails = mapper.readTree(json);

        AuthenticationResult authentication =
                new AuthenticationResult(
                        "Player",
                        UUID.randomUUID(),
                        "0",
                        "legacy",
                        false
                );

        Path gameDirectory = Path.of("C:/Minecraft Data/.minecraft");
        Path assetsDirectory = gameDirectory.resolve("assets");

        List<String> arguments = builder.build(
                authentication,
                versionDetails,
                gameDirectory,
                assetsDirectory
        );

        assertEquals("--username", arguments.get(0));
        assertEquals("Player", arguments.get(1));
        assertEquals("--gameDir", arguments.get(2));
        assertEquals(
                gameDirectory.toAbsolutePath().toString(),
                arguments.get(3)
        );
    }
}