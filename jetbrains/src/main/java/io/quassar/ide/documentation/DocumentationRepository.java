package io.quassar.ide.documentation;

import com.intellij.openapi.application.PathManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.util.concurrency.AppExecutorUtil;
import org.w3c.dom.Element;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.net.URI;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipInputStream;

public final class DocumentationRepository {
    private static final int LIMIT = 24 * 1024 * 1024;
    private static final Map<String, java.util.concurrent.CompletableFuture<Map<String,String>>> PENDING = new ConcurrentHashMap<>();
    private static final Map<String, Map<String, String>> SOURCES = new ConcurrentHashMap<>();
    private static final Map<String, Long> CHECKED = new ConcurrentHashMap<>();
    private DocumentationRepository() {}
    public static DocumentationIndex.Content find(Project project, Path current, String text, int offset) {
        if (project.getBasePath() == null) return new DocumentationIndex(Map.of("current", text)).at(text, offset);
        Path root = Path.of(project.getBasePath());
        for (Path parent = current.getParent(); parent != null && parent.startsWith(root); parent = parent.getParent())
            if (Files.isRegularFile(parent.resolve("pom.xml"))) { root = parent; break; }
        Map<String, String> local = folder(root, true);
        local.put(current.toString(), text);
        String model = source(root.resolve("pom.xml"));
        Map<String, String> remote = model == null ? Map.of() : SOURCES.getOrDefault(model, Map.of());
        if (model != null && model.startsWith("file:")) {
            try { remote = load(model); } catch (Exception ignored) {}
        } else if (model != null) {
            var loading = refresh(model);
            var application = com.intellij.openapi.application.ApplicationManager.getApplication();
            if (remote.isEmpty() && application != null && !application.isDispatchThread()) {
                long deadline = System.currentTimeMillis() + 10000;
                while (System.currentTimeMillis() < deadline) {
                    com.intellij.openapi.progress.ProgressManager.checkCanceled();
                    try { remote = loading.get(200, java.util.concurrent.TimeUnit.MILLISECONDS); break; }
                    catch (java.util.concurrent.TimeoutException waiting) { /* Check cancellation before waiting again. */ }
                    catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); break; }
                    catch (java.util.concurrent.ExecutionException unavailable) { break; }
                }
            }
        }
        return new DocumentationIndex(local, remote).at(text, offset);
    }
    private static boolean included(Path file) {
        for (Path part : file) if (Set.of(".git", "node_modules", "target", "out", "build", ".idea").contains(part.toString())) return false;
        return true;
    }
    private static Map<String, String> folder(Path root, boolean openDocuments) {
        Map<String, String> sources = new LinkedHashMap<>();
        try {
            Files.walkFileTree(root, Set.of(), 12, new SimpleFileVisitor<>() {
                private int visited;
                @Override public FileVisitResult preVisitDirectory(Path directory, java.nio.file.attribute.BasicFileAttributes attrs) {
                    return included(root.relativize(directory)) ? FileVisitResult.CONTINUE : FileVisitResult.SKIP_SUBTREE;
                }
                @Override public FileVisitResult visitFile(Path path, java.nio.file.attribute.BasicFileAttributes attrs) throws IOException {
                    if (++visited > 10000 || sources.size() >= 1000) return FileVisitResult.TERMINATE;
                    if (!path.toString().endsWith(".tara") || attrs.size() > 2 * 1024 * 1024 || !attrs.isRegularFile()) return FileVisitResult.CONTINUE;
                    String text = null;
                    if (openDocuments) {
                        var file = LocalFileSystem.getInstance().findFileByNioFile(path);
                        var document = file == null ? null : FileDocumentManager.getInstance().getCachedDocument(file);
                        if (document != null) text = document.getText();
                    }
                    sources.put(path.toString(), text == null ? Files.readString(path) : text);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ignored) {}
        return sources;
    }
    public static void prefetch(Project project) {
        if (project.getBasePath() == null) return;
        Path root = Path.of(project.getBasePath());
        AppExecutorUtil.getAppExecutorService().submit(() -> {
            try (var files = Files.find(root, 8, (path, attrs) -> attrs.isRegularFile() && path.getFileName().toString().equals("pom.xml") && included(root.relativize(path)))) {
                files.limit(100).forEach(path -> { String model = source(path); if (model != null) refresh(model); });
            } catch (IOException ignored) {}
        });
    }
    private static synchronized java.util.concurrent.CompletableFuture<Map<String,String>> refresh(String source) {
        if (System.currentTimeMillis() - CHECKED.getOrDefault(source, 0L) < 300000)
            return java.util.concurrent.CompletableFuture.completedFuture(SOURCES.getOrDefault(source, Map.of()));
        var existing = PENDING.get(source);
        if (existing != null) return existing;
        var loading = new java.util.concurrent.CompletableFuture<Map<String,String>>();
        PENDING.put(source, loading);
        AppExecutorUtil.getAppExecutorService().submit(() -> {
            try {
                var sources = load(source);
                SOURCES.put(source, sources);
                loading.complete(sources);
            } catch (Exception unavailable) { loading.complete(Map.of()); }
            finally { CHECKED.put(source, System.currentTimeMillis()); PENDING.remove(source); }
        });
        return loading;
    }
    private static Map<String, String> load(String source) throws Exception {
        URI uri = URI.create(source);
        if (uri.getScheme().equals("file")) {
            Path path = Path.of(uri);
            if (Files.isDirectory(path)) return folder(path, false);
            if (path.toString().endsWith(".tara")) return Map.of(source, Files.readString(path));
            return unzip(Files.readAllBytes(path), source);
        }
        if (!Set.of("https", "http").contains(uri.getScheme())) return Map.of();
        String key = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8)));
        Path cache = PathManager.getSystemDir().resolve("quassar/documentation").resolve(key + ".zip");
        byte[] bytes;
        if (Files.isRegularFile(cache) && System.currentTimeMillis() - Files.getLastModifiedTime(cache).toMillis() < 300000) bytes = Files.readAllBytes(cache);
        else {
            var connection = (HttpURLConnection) uri.toURL().openConnection();
            connection.setConnectTimeout(5000); connection.setReadTimeout(10000);
            try (var input = connection.getInputStream()) {
                bytes = input.readNBytes(LIMIT + 1);
                if (bytes.length > LIMIT) throw new IOException("Documentation archive is too large");
                Files.createDirectories(cache.getParent()); Files.write(cache, bytes);
            } finally { connection.disconnect(); }
        }
        return unzip(bytes, source);
    }
    public static Map<String, String> unzip(byte[] bytes, String source) throws IOException {
        if (bytes.length > LIMIT) throw new IOException("Documentation archive is too large");
        Map<String, String> result = new LinkedHashMap<>(); int total = 0, count = 0;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > 2000) throw new IOException("Too many documentation files");
                if (entry.isDirectory()) continue;
                byte[] content = zip.readNBytes(2 * 1024 * 1024 + 1);
                total += content.length;
                if (content.length > 2 * 1024 * 1024 || total > LIMIT) throw new IOException("Documentation content is too large");
                if (entry.getName().endsWith(".tara")) result.put(source + "!/" + entry.getName(), new String(content, StandardCharsets.UTF_8));
            }
        }
        return result;
    }
    public static String source(Path pom) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            var document = factory.newDocumentBuilder().parse(pom.toFile());
            Map<String, String> properties = new HashMap<>();
            properties.put("basedir", pom.getParent().toString()); properties.put("project.basedir", pom.getParent().toString());
            var sections = document.getElementsByTagName("properties");
            for (int i = 0; i < sections.getLength(); i++) for (var child = sections.item(i).getFirstChild(); child != null; child = child.getNextSibling())
                if (child instanceof Element element) properties.put(element.getTagName(), element.getTextContent().strip());
            Set<String> urls = new LinkedHashSet<>();
            var plugins = document.getElementsByTagName("plugin");
            for (int i = 0; i < plugins.getLength(); i++) {
                Element plugin = (Element) plugins.item(i);
                if (!"io.quassar".equals(child(plugin, "groupId")) || !"maven-plugin".equals(child(plugin, "artifactId"))) continue;
                var configuration = plugin.getElementsByTagName("configuration");
                if (configuration.getLength() == 0) continue;
                Element config = (Element) configuration.item(0);
                String value = child(config, "input-model");
                if (value == null) { var inputs = config.getElementsByTagName("input"); if (inputs.getLength() > 0) value = child((Element) inputs.item(0), "model"); }
                if (value == null) continue;
                for (int round = 0; round < 10; round++) for (var entry : properties.entrySet()) value = value.replace("${" + entry.getKey() + "}", entry.getValue());
                if (!value.contains("${")) urls.add(value);
            }
            return urls.size() == 1 ? urls.iterator().next() : null;
        } catch (Exception ignored) { return null; }
    }
    private static String child(Element parent, String name) {
        for (var node = parent.getFirstChild(); node != null; node = node.getNextSibling())
            if (node instanceof Element element && element.getTagName().equals(name)) return element.getTextContent().strip();
        return null;
    }
}
