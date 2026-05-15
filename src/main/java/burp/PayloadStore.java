package burp;

import java.io.*;
import java.util.*;

public class PayloadStore {

    private String basePath;
    // category → (filename → payloads)
    private final Map<String, Map<String, List<String>>> data = new LinkedHashMap<>();

    public PayloadStore(String basePath) {
        this.basePath = basePath;
    }

    public void setBasePath(String path) {
        this.basePath = path;
    }

    public String getBasePath() {
        return basePath;
    }

    // Binary-extension files to skip inside Intruder directories
    private static final Set<String> BINARY_EXTS = new HashSet<>(Arrays.asList(
            "png", "jpg", "jpeg", "gif", "svg", "swf", "pdf", "zip", "jar",
            "class", "exe", "dll", "so", "bin", "ico", "woff", "woff2"
    ));

    // Files/* .txt files that are NOT injection signatures (crypto key lists, search dorks, etc.)
    private static final Set<String> NON_SIGNATURE_FILES = new HashSet<>(Arrays.asList(
            "MachineKeys.txt",       // Known .NET MachineKey values — not HTTP injection payloads
            "github-dorks.txt"       // GitHub search queries — not HTTP request payloads
    ));

    public void load() {
        data.clear();
        File base = new File(basePath);
        if (!base.exists() || !base.isDirectory()) return;

        File[] categories = base.listFiles(File::isDirectory);
        if (categories == null) return;
        Arrays.sort(categories, Comparator.comparing(File::getName));

        for (File cat : categories) {
            String name = cat.getName();
            if (name.startsWith("_") || name.startsWith(".")) continue;

            Map<String, List<String>> files = new LinkedHashMap<>();

            // 1) Intruder / Intruders directory (any extension incl. no-ext, .fuzz, etc.)
            File intruderDir = findSubdir(cat, "Intruder", "Intruders");
            collectTextFiles(intruderDir, files);

            // 2) Files directory — .txt only (other extensions are binary/script assets)
            File filesDir = findSubdir(cat, "Files");
            collectTxtFiles(filesDir, files);

            if (!files.isEmpty()) {
                data.put(name, files);
            }
        }
    }

    private void collectTextFiles(File dir, Map<String, List<String>> out) {
        if (dir == null) return;
        File[] arr = dir.listFiles(f -> f.isFile() && isTextPayload(f));
        if (arr == null) return;
        Arrays.sort(arr, Comparator.comparing(File::getName));
        for (File f : arr) {
            List<String> payloads = readLines(f);
            if (!payloads.isEmpty()) out.put(f.getName(), payloads);
        }
    }

    private void collectTxtFiles(File dir, Map<String, List<String>> out) {
        if (dir == null) return;
        File[] arr = dir.listFiles(f -> f.isFile()
                && f.getName().endsWith(".txt")
                && !NON_SIGNATURE_FILES.contains(f.getName()));
        if (arr == null) return;
        Arrays.sort(arr, Comparator.comparing(File::getName));
        for (File f : arr) {
            List<String> payloads = readLines(f);
            if (!payloads.isEmpty()) out.put(f.getName(), payloads);
        }
    }

    private File findSubdir(File parent, String... names) {
        File[] children = parent.listFiles(File::isDirectory);
        if (children == null) return null;
        for (File child : children) {
            for (String name : names) {
                if (child.getName().equalsIgnoreCase(name)) return child;
            }
        }
        return null;
    }

    private boolean isTextPayload(File f) {
        String fname = f.getName();
        int dot = fname.lastIndexOf('.');
        if (dot < 0) return true;                     // no extension — treat as text
        String ext = fname.substring(dot + 1).toLowerCase();
        return !BINARY_EXTS.contains(ext);            // accept .txt, .fuzz, etc.
    }

    private List<String> readLines(File file) {
        List<String> lines = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) {
                    lines.add(line);
                }
            }
        } catch (IOException ignored) {}
        return lines;
    }

    public Set<String> getCategories() {
        return data.keySet();
    }

    public Map<String, List<String>> getFiles(String category) {
        return data.getOrDefault(category, Collections.emptyMap());
    }

    public List<String> getPayloads(String category, String filename) {
        Map<String, List<String>> files = data.get(category);
        if (files == null) return Collections.emptyList();
        return files.getOrDefault(filename, Collections.emptyList());
    }

    public int getCategoryCount() {
        return data.size();
    }

    public int getTotalPayloadCount() {
        int total = 0;
        for (Map<String, List<String>> files : data.values())
            for (List<String> p : files.values())
                total += p.size();
        return total;
    }

    public static class SearchResult {
        public final String category;
        public final String filename;
        public final String payload;

        public SearchResult(String category, String filename, String payload) {
            this.category = category;
            this.filename = filename;
            this.payload = payload;
        }
    }

    public List<SearchResult> search(String query) {
        if (query == null || query.trim().isEmpty()) return Collections.emptyList();
        String lower = query.toLowerCase();
        List<SearchResult> results = new ArrayList<>();

        outer:
        for (Map.Entry<String, Map<String, List<String>>> catEntry : data.entrySet()) {
            for (Map.Entry<String, List<String>> fileEntry : catEntry.getValue().entrySet()) {
                for (String payload : fileEntry.getValue()) {
                    if (payload.toLowerCase().contains(lower)) {
                        results.add(new SearchResult(catEntry.getKey(), fileEntry.getKey(), payload));
                        if (results.size() >= 500) break outer;
                    }
                }
            }
        }
        return results;
    }
}
