package org.ngplatform.profile.api;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Stands in for Keycloak: a token endpoint and GET /admin/realms/platform/users/{id}/federated-identity. */
public class KeycloakAdminStub implements QuarkusTestResourceLifecycleManager {

    /** Federated identities as JSON by user ID; a user that is not here gets 404. */
    static final Map<String, String> IDENTITIES = new ConcurrentHashMap<>();
    /** Answer every request with this status and no reason; 0 answers normally. */
    static volatile int failWith;

    private HttpServer server;

    @Override
    public Map<String, String> start() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/realms/platform/protocol/openid-connect/token", x -> respond(x, 200,
                "{\"access_token\":\"stub\",\"expires_in\":300,\"token_type\":\"Bearer\"}"));
        server.createContext("/admin/realms/platform/users/", x -> {
            String[] path = x.getRequestURI().getPath().split("/");
            String identities = path.length == 7 && "federated-identity".equals(path[6]) ? IDENTITIES.get(path[5]) : null;
            if (failWith != 0) {
                respond(x, failWith, "{}");
            } else if (identities == null) {
                respond(x, 404, "{\"error\":\"User not found\"}");
            } else {
                respond(x, 200, identities);
            }
        });
        server.start();
        return Map.of("quarkus.keycloak.admin-client.server-url",
                "http://localhost:" + server.getAddress().getPort(),
                "quarkus.keycloak.admin-client.client-secret", "stub");
    }

    @Override
    public void stop() {
        server.stop(0);
    }

    private static void respond(HttpExchange x, int status, String json) throws IOException {
        x.getRequestBody().readAllBytes();
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders(status, body.length);
        x.getResponseBody().write(body);
        x.close();
    }
}
