/*
 * Spevník builder (Java 17+, spúšťa sa bez kompilácie).
 *
 * Použitie (z koreňa projektu):
 *     java .claude/skills/spevnik-chordpro/scripts/Build.java            # piesne/*.cho -> index.html
 *     java .claude/skills/spevnik-chordpro/scripts/Build.java --serve    # vývoj: http://localhost:8000/
 *     java .claude/skills/spevnik-chordpro/scripts/Build.java --serve --lan   # aj pre telefón v rovnakej Wi-Fi
 *     java .../Build.java --songs moje/piesne --events moje/udalosti --out dist/spevnik.html --template index.html
 *
 * - Vloží piesne do šablóny namiesto /*__SONGS__*\/null -> samostatný HTML (funguje offline, aj z file://).
 * - --serve: pri každom načítaní stránky postaví HTML nanovo z aktuálnych .cho (stačí refresh v prehliadači).
 * - Udalosti (omše a pod.) z udalosti/*.txt vloží namiesto /*__EVENTS__*\/null; priečinok je nepovinný.
 * - Upozorní na extrémne dlhé riadky (renderer zalomenie zvláda, ale text je potom ťažko čitateľný).
 */
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class Build {

    static final int MAX_CHARS_WITH_MIDCHORDS = 70; // veľmi dlhé riadky sa na mobile zalomia na 3+ riadky
    static final String SKILL_DIR = ".claude/skills/spevnik-chordpro";
    static final String MARKER = "/*__SONGS__*/null";
    static final String EVENTS_MARKER = "/*__EVENTS__*/null";
    static final Pattern DIRECTIVE = Pattern.compile("^\\{\\s*([A-Za-z_]+)\\s*:?\\s*(.*?)\\s*\\}$");
    static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    static final Pattern CHORD = Pattern.compile("\\[[^\\]]+\\]");
    static final List<String> EXTENSIONS = List.of(".cho", ".chopro", ".crd", ".pro");

    record Song(String file, String text) {}

    public static void main(String[] args) throws IOException {
        String songs = null, events = null, template = null, out = "index.html";
        boolean serve = false, lan = false;
        int port = 8000;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--songs" -> songs = args[++i];
                case "--events" -> events = args[++i];
                case "--template" -> template = args[++i];
                case "--out" -> out = args[++i];
                case "--serve" -> serve = true;
                case "--lan" -> lan = true;
                case "--port" -> port = Integer.parseInt(args[++i]);
                default -> fail("Neznámy argument: " + args[i]);
            }
        }
        Path songsDir = Path.of(songs != null ? songs : firstExisting("piesne", "songs", "assets/songs", SKILL_DIR + "/assets/songs"));
        Path eventsDir = Path.of(events != null ? events : Files.isDirectory(Path.of("udalosti")) ? "udalosti" : "events");
        // šablóna zo skillu má prednosť: index.html v koreni je výstup buildu (GitHub Pages), nie šablóna
        Path templateFile = Path.of(template != null ? template : firstExisting(SKILL_DIR + "/assets/index.html", "assets/index.html"));

        if (serve) {
            serve(songsDir, eventsDir, templateFile, port, lan);
            return;
        }

        List<Song> data = readSongs(songsDir);
        List<Song> evs = readEvents(eventsDir);
        Path outFile = Path.of(out).toAbsolutePath();
        Files.createDirectories(outFile.getParent());
        Files.writeString(outFile, render(templateFile, data, evs), StandardCharsets.UTF_8);

        System.out.println("OK: " + data.size() + " piesní (" + songsDir + "), " + evs.size() + " udalostí -> " + out);
        for (Song s : data) lint(s).forEach(w -> System.out.println("POZOR " + w));
        lintEvents(data, evs).forEach(w -> System.out.println("POZOR " + w));
    }

    static void serve(Path songsDir, Path eventsDir, Path templateFile, int port, boolean lan) throws IOException {
        // --lan: počúva na všetkých rozhraniach, aby sa dalo pripojiť z telefónu v rovnakej sieti
        InetSocketAddress addr = lan ? new InetSocketAddress(port) : new InetSocketAddress("127.0.0.1", port);
        HttpServer server = HttpServer.create(addr, 0);
        server.createContext("/", ex -> {
            byte[] body;
            int status = 200;
            try {
                List<Song> data = readSongs(songsDir);
                List<Song> evs = readEvents(eventsDir);
                for (Song s : data) lint(s).forEach(w -> System.out.println("POZOR " + w));
                lintEvents(data, evs).forEach(w -> System.out.println("POZOR " + w));
                body = render(templateFile, data, evs).getBytes(StandardCharsets.UTF_8);
            } catch (Exception e) {
                status = 500;
                body = ("<pre>" + e.getMessage() + "</pre>").getBytes(StandardCharsets.UTF_8);
            }
            ex.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            ex.getResponseHeaders().set("Cache-Control", "no-store");
            ex.sendResponseHeaders(status, body.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(body); }
        });
        server.start();
        System.out.println("Spevník beží na http://localhost:" + port + "/  (piesne: " + songsDir + ", Ctrl+C ukončí)");
        if (lan) {
            List<String> ips = lanAddresses();
            if (ips.isEmpty()) System.out.println("Nenašiel som adresu v lokálnej sieti (je Mac pripojený na Wi-Fi?)");
            for (String ip : ips) System.out.println("Na telefóne (rovnaká Wi-Fi): http://" + ip + ":" + port + "/");
        }
    }

    static List<String> lanAddresses() throws SocketException {
        List<String> ips = new ArrayList<>();
        for (NetworkInterface ni : NetworkInterface.networkInterfaces().toList()) {
            if (!ni.isUp() || ni.isLoopback() || ni.isVirtual() || ni.isPointToPoint()) continue; // bez VPN tunelov
            ni.inetAddresses()
              .filter(a -> a instanceof Inet4Address && a.isSiteLocalAddress())
              .forEach(a -> ips.add(a.getHostAddress()));
        }
        return ips;
    }

    static List<Song> readSongs(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) throw new IOException("Priečinok " + dir + " neexistuje");
        List<Song> data = readFiles(dir, EXTENSIONS);
        if (data.isEmpty()) throw new IOException("V " + dir + " nie sú žiadne .cho súbory");
        return data;
    }

    /** Udalosti sú nepovinné – chýbajúci priečinok = žiadne udalosti. */
    static List<Song> readEvents(Path dir) throws IOException {
        return Files.isDirectory(dir) ? readFiles(dir, List.of(".txt")) : List.of();
    }

    static List<Song> readFiles(Path dir, List<String> exts) throws IOException {
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = s.filter(p -> {
                        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return exts.stream().anyMatch(n::endsWith);
                    })
                    .sorted((a, b) -> a.getFileName().toString().compareTo(b.getFileName().toString()))
                    .toList();
        }
        List<Song> data = new ArrayList<>();
        for (Path f : files) {
            String text = Files.readString(f, StandardCharsets.UTF_8).replace("\r\n", "\n").replace('\r', '\n');
            data.add(new Song(f.getFileName().toString(), text));
        }
        return data;
    }

    static String render(Path templateFile, List<Song> data, List<Song> events) throws IOException {
        String html = Files.readString(templateFile, StandardCharsets.UTF_8);
        if (!html.contains(MARKER)) throw new IOException("Šablóna " + templateFile + " neobsahuje " + MARKER);
        return html.replace(MARKER, json(data)).replace(EVENTS_MARKER, json(events));
    }

    static String json(List<Song> data) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < data.size(); i++) {
            if (i > 0) json.append(", ");
            json.append("{\"file\": ").append(jsonString(data.get(i).file()))
                .append(", \"text\": ").append(jsonString(data.get(i).text())).append('}');
        }
        json.append(']');
        // "</" by v <script> ukončilo blok (</script>), preto <\/
        return json.toString().replace("</", "<\\/");
    }

    /** Rovnaké pravidlá ako v šablóne: bez diakritiky, malé písmená, pomlčky. */
    static String slug(String s) {
        String t = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return t.replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
    }

    /** Upozorní na pieseň v udalosti, ktorú nenájde (preklep v názve) a na zlý dátum. */
    static List<String> lintEvents(List<Song> songs, List<Song> events) {
        Set<String> keys = new HashSet<>();
        for (Song s : songs) {
            String f = slug(s.file().replaceAll("\\.[^.]+$", ""));
            keys.add(f);
            keys.add(f.replaceAll("^\\d+-", ""));
            for (String line : s.text().split("\n")) {
                Matcher m = DIRECTIVE.matcher(line.strip());
                if (m.matches() && m.group(1).equalsIgnoreCase("title")) keys.add(slug(m.group(2)));
            }
        }
        List<String> warns = new ArrayList<>();
        for (Song e : events) {
            String[] lines = e.text().split("\n", -1);
            boolean hasDate = false;
            for (int n = 0; n < lines.length; n++) {
                String l = lines[n].strip();
                if (l.isEmpty() || l.startsWith("#") || l.endsWith(":")) continue;
                Matcher m = DIRECTIVE.matcher(l);
                if (m.matches()) {
                    if (m.group(1).equalsIgnoreCase("date")) {
                        hasDate = true;
                        if (!DATE.matcher(m.group(2)).matches())
                            warns.add(e.file() + ":" + (n + 1) + ": dátum píš ako RRRR-MM-DD (napr. 2026-12-24)");
                    }
                    continue;
                }
                String ref = l.replaceAll("^\\d+[.)]\\s+", "").replaceAll("^[-*•]\\s*", "")
                              .replaceAll("(?i)\\.(cho|chopro|crd|pro)$", "");
                if (!keys.contains(slug(ref)))
                    warns.add(e.file() + ":" + (n + 1) + ": pieseň „" + ref + "“ sa nenašla");
            }
            if (!hasDate) warns.add(e.file() + ": chýba {date: RRRR-MM-DD}");
        }
        return warns;
    }

    static List<String> lint(Song song) {
        List<String> warns = new ArrayList<>();
        String[] lines = song.text().split("\n", -1);
        for (int n = 0; n < lines.length; n++) {
            String line = lines[n];
            String t = line.stripLeading();
            if (t.startsWith("{") || t.startsWith("#")) continue;
            int chords = 0;
            for (Matcher m = CHORD.matcher(line); m.find(); ) chords++;
            String plain = CHORD.matcher(line).replaceAll("").strip();
            int len = plain.codePointCount(0, plain.length());
            if (chords >= 2 && len > MAX_CHARS_WITH_MIDCHORDS)
                warns.add(song.file() + ":" + (n + 1) + ": veľmi dlhý riadok (" + len + " znakov) – zváž rozdelenie");
        }
        return warns;
    }

    static String jsonString(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                case '\b' -> b.append("\\b");
                case '\f' -> b.append("\\f");
                default -> {
                    if (c < 0x20 || c == ' ' || c == ' ') b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        return b.append('"').toString();
    }

    static String firstExisting(String... paths) {
        for (String p : paths) if (Files.exists(Path.of(p))) return p;
        fail("Nenašiel som žiadne z: " + String.join(", ", paths));
        return null;
    }

    static void fail(String msg) {
        System.err.println(msg);
        System.exit(1);
    }
}
