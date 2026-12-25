package io.github.r3tr0.elipse.version;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

public class VersionManifestService {

    private static final String MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private final HttpClient httpClient;
    private final ObjectMapper mapper;

    public VersionManifestService(){
        this.httpClient = HttpClient.newHttpClient();
        this.mapper = new ObjectMapper();
    }

    public List<MinecraftVersion> getVersions() throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(MANIFEST_URL)).GET().build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("error to get the manifesto. Http: " + response.statusCode());
        }

        JsonNode root = mapper.readTree(response.body());
        JsonNode versionsNode = root.get("versions");

        List<MinecraftVersion> versions = new ArrayList<>();

        for (JsonNode node : versionsNode){
            MinecraftVersion version = new MinecraftVersion(node.get("id").asText(), node.get("type").asText(), node.get("url").asText());
            versions.add(version);
        }
        return versions;
    }

    public List<MinecraftVersion> getReleaseVersions() throws IOException, InterruptedException {
        List<MinecraftVersion> allVersions = getVersions();
        return allVersions.stream().filter(version -> version.getType().equals("release")).toList();
    }

    public JsonNode getVersionDetails(MinecraftVersion version) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(version.getUrl())).GET().build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200){
            throw new IOException("Error to check the details of the version. HTTP: " + response.statusCode());
        };

        return mapper.readTree(response.body());
    }
}
