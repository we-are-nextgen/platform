package org.ngplatform.repo.api;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Stands in for api.github.com. It generates the App's key pair at start, hands the private key to the service as
 * PKCS#1 PEM (the form GitHub gives out) and checks every App JWT against the public key, so no key is committed.
 */
public class FakeGitHub implements QuarkusTestResourceLifecycleManager {

    static final String APP_ID = "4242";

    /** Repositories by installation, as GitHub's JSON objects. */
    static final Map<Long, List<String>> REPOSITORIES = new ConcurrentHashMap<>();
    /** Installation tokens minted, by installation. */
    static final Map<Long, AtomicInteger> MINTED = new ConcurrentHashMap<>();
    /** Installations GitHub no longer knows. */
    static final Set<Long> GONE = ConcurrentHashMap.newKeySet();
    /** Installations whose rate limit is spent. */
    static final Set<Long> LIMITED = ConcurrentHashMap.newKeySet();
    /** Installations for which GitHub answers 502. */
    static final Set<Long> DOWN = ConcurrentHashMap.newKeySet();
    /** Installations whose next request with a token is refused with 401 (a revoked token). */
    static final Set<Long> REVOKE_NEXT = ConcurrentHashMap.newKeySet();
    /** Items by repository and path, as GitHub's JSON: "{repoId}/pulls/42" for GET /repositories/{repoId}/pulls/42. */
    static final Map<String, String> ITEMS = new ConcurrentHashMap<>();
    /** Item requests, by repository and path. */
    static final Map<String, AtomicInteger> ITEM_READS = new ConcurrentHashMap<>();
    /** Accounts by ID, as GitHub's JSON for GET /user/{id}. */
    static final Map<Long, String> ACCOUNTS = new ConcurrentHashMap<>();
    /** Account requests, by account. */
    static final Map<Long, AtomicInteger> ACCOUNT_READS = new ConcurrentHashMap<>();
    /** App JWTs GitHub refused. */
    static final AtomicInteger REFUSED_JWTS = new AtomicInteger();

    private static KeyPair keys;
    private HttpServer server;

    static String repository(long id, String fullName, boolean isPrivate) {
        return """
                {"id":%d,"full_name":"%s","default_branch":"main","private":%s,"owner":{"login":"x"}}"""
                .formatted(id, fullName, isPrivate);
    }

    static String account(long id, String login, int publicRepos) {
        return "{\"id\":%d,\"login\":\"%s\",\"created_at\":\"2015-03-01T10:00:00Z\",\"public_repos\":%d,\"bio\":\"x\"}"
                .formatted(id, login, publicRepos);
    }

    static String user(long id, String login) {
        return "{\"id\":%d,\"login\":\"%s\"}".formatted(id, login);
    }

    static String pullRequest(long repo, int number, long author, String state, boolean merged) {
        return """
                {"number":%d,"state":"%s","merged":%s,"merged_at":%s,"title":"secret title","body":"secret body",
                 "user":%s,"head":{"sha":"%s"},"html_url":"https://github.com/acme/r%d/pull/%d"}"""
                .formatted(number, state, merged, merged ? "\"2026-12-01T10:00:00Z\"" : "null", user(author, "dev"),
                        "a".repeat(40), repo, number);
    }

    static String review(long repo, int number, long reviewId, long author, String state) {
        return """
                {"id":%d,"state":"%s","body":"secret","user":%s,"commit_id":"%s",
                 "html_url":"https://github.com/acme/r%d/pull/%d#pullrequestreview-%d"}"""
                .formatted(reviewId, state, user(author, "reviewer"), "b".repeat(40), repo, number, reviewId);
    }

    static String compare(long repo, String base, String head, long... authors) {
        StringBuilder commits = new StringBuilder();
        for (int i = 0; i < authors.length; i++) {
            commits.append(i == 0 ? "" : ",").append("{\"sha\":\"%s\",\"author\":%s}"
                    .formatted(i == authors.length - 1 ? head : "c".repeat(39) + i, user(authors[i], "dev" + i)));
        }
        return "{\"status\":\"ahead\",\"total_commits\":%d,\"commits\":[%s],\"html_url\":\"https://github.com/acme/r%d/compare/%s...%s\"}"
                .formatted(authors.length, commits, repo, base, head);
    }

    static String commit(long repo, String sha, Long author) {
        return "{\"sha\":\"%s\",\"author\":%s,\"html_url\":\"https://github.com/acme/r%d/commit/%s\"}"
                .formatted(sha, author == null ? "null" : user(author, "dev"), repo, sha);
    }

    static String issue(long repo, int number, long author, String state, boolean isPullRequest) {
        return "{\"number\":%d,\"state\":\"%s\",\"title\":\"secret\",\"user\":%s,%s\"html_url\":\"https://github.com/acme/r%d/issues/%d\"}"
                .formatted(number, state, user(author, "dev"), isPullRequest ? "\"pull_request\":{}," : "", repo,
                        number);
    }

    @Override
    public Map<String, String> start() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            keys = generator.generateKeyPair();
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/app/installations/", this::mint);
        server.createContext("/installation/repositories", x -> withToken(x, installation ->
                respond(x, 200, "{\"total_count\":%d,\"repositories\":[%s]}".formatted(
                        REPOSITORIES.getOrDefault(installation, List.of()).size(),
                        String.join(",", page(installation, x))))));
        server.createContext("/user/", x -> withToken(x, installation -> {
            long id = Long.parseLong(x.getRequestURI().getPath().substring("/user/".length()));
            ACCOUNT_READS.computeIfAbsent(id, i -> new AtomicInteger()).incrementAndGet();
            String found = ACCOUNTS.get(id);
            respond(x, found == null ? 404 : 200, found == null ? "{\"message\":\"Not Found\"}" : found);
        }));
        server.createContext("/repositories/", x -> withToken(x, installation -> {
            String path = x.getRequestURI().getPath().substring("/repositories/".length());
            String id = path.contains("/") ? path.substring(0, path.indexOf('/')) : path;
            String found = REPOSITORIES.getOrDefault(installation, List.of()).stream()
                    .filter(r -> r.startsWith("{\"id\":" + id + ",")).findFirst().orElse(null);
            if (found != null && !path.equals(id)) {
                // an item: only from a repository the installation reaches
                ITEM_READS.computeIfAbsent(path, p -> new AtomicInteger()).incrementAndGet();
                found = ITEMS.get(path);
            }
            if (found == null) {
                respond(x, 404, "{\"message\":\"Not Found\"}");
            } else {
                respond(x, 200, found);
            }
        }));
        server.start();
        return Map.of("quarkus.rest-client.github.url", "http://localhost:" + server.getAddress().getPort(),
                "repo.github.app-id", APP_ID,
                "repo.github.private-key", pkcs1Pem());
    }

    @Override
    public void stop() {
        server.stop(0);
    }

    private void mint(HttpExchange x) throws IOException {
        String[] path = x.getRequestURI().getPath().split("/");
        long installation = Long.parseLong(path[3]);
        if (!"POST".equals(x.getRequestMethod()) || !validJwt(x.getRequestHeaders().getFirst("Authorization"))) {
            REFUSED_JWTS.incrementAndGet();
            respond(x, 401, "{\"message\":\"A JSON web token could not be decoded\"}");
            return;
        }
        if (GONE.contains(installation)) {
            respond(x, 404, "{\"message\":\"Not Found\"}");
            return;
        }
        int n = MINTED.computeIfAbsent(installation, i -> new AtomicInteger()).incrementAndGet();
        respond(x, 201, "{\"token\":\"ghs-%d-%d\",\"expires_at\":\"%s\"}"
                .formatted(installation, n, Instant.now().plusSeconds(3600)));
    }

    private interface Handler {
        void handle(long installation) throws IOException;
    }

    private void withToken(HttpExchange x, Handler handler) throws IOException {
        String auth = x.getRequestHeaders().getFirst("Authorization");
        if (auth == null || !auth.startsWith("Bearer ghs-")) {
            respond(x, 401, "{\"message\":\"Bad credentials\"}");
            return;
        }
        long installation = Long.parseLong(auth.substring("Bearer ghs-".length()).split("-")[0]);
        if (REVOKE_NEXT.remove(installation)) {
            respond(x, 401, "{\"message\":\"Bad credentials\"}");
        } else if (DOWN.contains(installation)) {
            respond(x, 502, "{\"message\":\"Server Error\"}");
        } else if (LIMITED.contains(installation)) {
            x.getResponseHeaders().add("X-RateLimit-Remaining", "0");
            x.getResponseHeaders().add("X-RateLimit-Reset", Long.toString(Instant.now().getEpochSecond() + 120));
            respond(x, 403, "{\"message\":\"API rate limit exceeded\"}");
        } else {
            handler.handle(installation);
        }
    }

    private static List<String> page(long installation, HttpExchange x) {
        Map<String, String> query = new ConcurrentHashMap<>();
        for (String pair : x.getRequestURI().getQuery().split("&")) {
            String[] kv = pair.split("=");
            query.put(kv[0], kv[1]);
        }
        int perPage = Integer.parseInt(query.get("per_page"));
        int page = Integer.parseInt(query.get("page"));
        List<String> all = REPOSITORIES.getOrDefault(installation, List.of());
        int from = Math.min(all.size(), (page - 1) * perPage);
        return all.subList(from, Math.min(all.size(), from + perPage));
    }

    private static boolean validJwt(String header) {
        if (header == null || !header.startsWith("Bearer ")) {
            return false;
        }
        String[] parts = header.substring("Bearer ".length()).split("\\.");
        if (parts.length != 3) {
            return false;
        }
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initVerify(keys.getPublic());
            signature.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            if (!signature.verify(Base64.getUrlDecoder().decode(parts[2]))) {
                return false;
            }
        } catch (Exception e) {
            return false;
        }
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        long now = Instant.now().getEpochSecond();
        long exp = Long.parseLong(payload.replaceAll(".*\"exp\":(\\d+).*", "$1"));
        long iat = Long.parseLong(payload.replaceAll(".*\"iat\":(\\d+).*", "$1"));
        return payload.contains("\"iss\":\"" + APP_ID + "\"") && exp > now && exp - iat <= 600 && iat <= now;
    }

    /** The private key as GitHub hands it out: PKCS#1, wrapped at 64 characters. */
    private static String pkcs1Pem() {
        byte[] pkcs8 = keys.getPrivate().getEncoded();
        byte[] pkcs1 = PemKeys.pkcs1(pkcs8);
        return PemKeys.pem("RSA PRIVATE KEY", pkcs1);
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
