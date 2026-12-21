package dev.kuonrei.client.live;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Proxy;
import java.net.Socket;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

final class LiveFeed {
    record Slot(Instant start, String title, String note) {}
    record Broadcast(boolean live, Instant start, String title) {}

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final String WIKI_HOST = "wiki.9on0.moe";
    private static final String WIKI_PAGE = "久远澪:直播周表";
    private static final URI WIKI_RAW = URI.create("https://" + WIKI_HOST + "/wiki/" + WIKI_PAGE + "/Data?action=raw");
    private static final URI WIKI_REVISIONS = URI.create("https://" + WIKI_HOST
            + "/api.php?action=query&prop=revisions&rvprop=ids%7Ctimestamp&rvlimit=1&format=json&formatversion=2&titles="
            + URLEncoder.encode(WIKI_PAGE + "/Data", StandardCharsets.UTF_8));
    private static final String ROOM_INFO = "https://api.live.bilibili.com/room/v1/Room/get_info?room_id=";

    private static final Pattern DOMAIN = Pattern.compile("(?i)[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"
            + "(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+");
    private static final Pattern V4 = Pattern.compile("(?:0|[1-9][0-9]{0,2})(?:\\.(?:0|[1-9][0-9]{0,2})){3}");
    private static final Pattern NUMERIC_HOST = Pattern.compile("(?i)(?:[0-9]+|0x[0-9a-f]+)(?:\\.(?:[0-9]+|0x[0-9a-f]+))*");
    private static final Pattern SHORT_DATE = Pattern.compile("(?:([0-9]{1,2})月)?([0-9]{1,2})日?");
    private static final Pattern WEEKDAY = Pattern.compile("(?:周|星期|礼拜)?([一二三四五六日天])");
    private static final Pattern SKIP = Pattern.compile("(?iU)^(?:休播|休息日?|休|停播|取消|待定|暂定|不播|未定|TBD)(?:$|[\\s\\p{P}].*)");
    private static final Pattern MC_FORMAT = Pattern.compile("(?i)§[0-9a-fk-orx]");
    private static final Pattern DECIMAL = Pattern.compile("[0-9]{1,10}");
    private static final Pattern HEX = Pattern.compile("[0-9a-fA-F]{1,8}");
    private static final DateTimeFormatter ROW_TIME = DateTimeFormatter.ofPattern("H:mm[:ss]", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter BILI_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);
    private static final int MAX_BODY = 256 * 1024;
    private static final int MAX_WIRE = MAX_BODY + 64 * 1024;
    private static final int MAX_LINE = 8192;

    // Platform DNS has no per-call timeout; keep any lingering lookups bounded.
    private static final ThreadPoolExecutor DNS = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8), task -> daemon(task, "kuonrei-live-dns"));
    private static final ScheduledThreadPoolExecutor DEADLINES = new ScheduledThreadPoolExecutor(1,
            task -> daemon(task, "kuonrei-live-deadline"));

    static {
        DEADLINES.setRemoveOnCancelPolicy(true);
    }

    private LiveFeed() {}

    /** Non-blocking URL check; DNS and destination checks are repeated before any connection. */
    static boolean validSource(String url) {
        try {
            isWikiSchedule(source(url));
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /** Null or blank selects the built-in wiki. Only slots that have not started are returned. */
    static List<Slot> schedule(String url) throws Exception {
        URI uri = url == null || url.isBlank() ? WIKI_RAW : source(url);
        boolean wiki = isWikiSchedule(uri);
        Response raw = get(wiki ? WIKI_RAW : uri);
        Instant anchor = raw.modified();
        if (anchor != null && anchor.isAfter(Instant.now())) anchor = null;
        if (wiki && anchor == null) {
            Revision revision = wikiRevision();
            if (revision != null && !revision.timestamp().isAfter(Instant.now())) {
                // Match the timestamp to the body even if the page is edited between requests.
                try {
                    raw = get(URI.create(WIKI_RAW + "&oldid=" + revision.id()));
                    anchor = revision.timestamp();
                } catch (IOException ignored) {
                    // The original response can still supply explicitly dated rows.
                }
            }
        }
        Instant now = Instant.now();
        JsonArray rows = array(parse(raw.body()).get("rows"));
        if (rows == null) throw new IOException("Invalid schedule data");

        List<Row> parsed = new ArrayList<>();
        for (JsonElement value : rows) {
            if (!value.isJsonObject()) continue;
            Row row = row(value.getAsJsonObject());
            if (row != null) parsed.add(row);
        }
        LocalDate monday = inferWeek(parsed, anchor);
        List<Slot> slots = new ArrayList<>();
        for (Row row : parsed) {
            if (row.time() == null || SKIP.matcher(row.title()).matches() || SKIP.matcher(row.note()).matches()) continue;
            LocalDate day = row.date() != null ? row.date() : monday == null ? null : inWeek(row, monday);
            if (day == null) continue;
            Instant start = day.atTime(row.time()).atZone(SHANGHAI).toInstant();
            if (!start.isBefore(now)) slots.add(new Slot(start, row.title(), row.note()));
        }
        slots.sort(Comparator.comparing(Slot::start));
        return List.copyOf(slots);
    }

    static Broadcast live(long room) throws Exception {
        if (room <= 0) throw new IllegalArgumentException("Invalid live room");
        JsonObject result = parse(get(URI.create(ROOM_INFO + room)).body());
        if (!"0".equals(scalar(result.get("code"))) || !result.has("data") || !result.get("data").isJsonObject()) {
            throw new IOException("Invalid live status response");
        }
        JsonObject data = result.getAsJsonObject("data");
        String status = scalar(data.get("live_status"));
        if (!status.matches("[0-9]+")) throw new IOException("Missing live status");
        boolean live = "1".equals(status);
        Instant start = null;
        if (live) {
            try {
                LocalDateTime time = LocalDateTime.parse(scalar(data.get("live_time")), BILI_TIME);
                if (time.getYear() > 1970) {
                    Instant candidate = time.atZone(SHANGHAI).toInstant();
                    if (!candidate.isAfter(Instant.now())) start = candidate;
                }
            } catch (DateTimeException ignored) {
                // Unavailable, often reported as 0000-00-00 00:00:00.
            }
        }
        return new Broadcast(live, start, clean(scalar(data.get("title")), 160));
    }

    private record Row(LocalDate date, int month, int day, DayOfWeek weekday, LocalTime time, String title, String note) {}
    private record Response(String body, Instant modified) {}
    private record Revision(long id, Instant timestamp) {}

    private static Row row(JsonObject value) {
        String text = scalar(value.get("date")).strip();
        String weekText = scalar(value.get("weekday")).strip();
        var w = WEEKDAY.matcher(weekText);
        DayOfWeek weekday = w.matches() ? DayOfWeek.of(Math.min(7, "一二三四五六日天".indexOf(w.group(1)) + 1)) : null;
        if (weekday == null && !weekText.isEmpty()) return null;

        LocalDate date = null;
        int month = 0;
        int day = 0;
        if (!text.isEmpty()) {
            var shortDate = SHORT_DATE.matcher(text);
            if (shortDate.matches()) {
                day = Integer.parseInt(shortDate.group(2));
                if (shortDate.group(1) != null) {
                    month = Integer.parseInt(shortDate.group(1));
                    if (month < 1 || month > 12) return null;
                }
                if (day < 1 || day > 31) return null;
            } else {
                try {
                    date = LocalDate.parse(text, DateTimeFormatter.ISO_LOCAL_DATE);
                } catch (DateTimeException ex) {
                    return null;
                }
            }
        }
        if (date == null && day == 0 && weekday == null) return null;
        if (date != null && weekday != null && date.getDayOfWeek() != weekday) return null;
        LocalTime time = null;
        try {
            time = LocalTime.parse(scalar(value.get("time")).strip(), ROW_TIME);
        } catch (DateTimeException ignored) {
            // Off days still constrain the inferred week.
        }
        String title = scalar(value.get("content"));
        if (title.isEmpty()) title = scalar(value.get("title"));
        return new Row(date, month, day, weekday, time, clean(title, 160), clean(scalar(value.get("note")), 320));
    }

    private static LocalDate inferWeek(List<Row> rows, Instant anchor) {
        if (anchor == null || rows.stream().noneMatch(row -> row.date() == null)) return null;
        LocalDate first = anchor.atZone(SHANGHAI).toLocalDate()
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        // A dated row can distinguish a schedule published in advance from the revision week.
        boolean dated = rows.stream().anyMatch(row -> row.day() != 0 || row.date() != null);
        if (rows.stream().allMatch(row -> inWeek(row, first) != null)) return first;
        LocalDate next = first.plusWeeks(1);
        return dated && rows.stream().allMatch(row -> inWeek(row, next) != null) ? next : null;
    }

    private static LocalDate inWeek(Row row, LocalDate monday) {
        if (row.date() != null) {
            return !row.date().isBefore(monday) && row.date().isBefore(monday.plusWeeks(1)) ? row.date() : null;
        }
        for (int i = 0; i < 7; i++) {
            LocalDate date = monday.plusDays(i);
            if ((row.weekday() == null || date.getDayOfWeek() == row.weekday())
                    && (row.day() == 0 || date.getDayOfMonth() == row.day())
                    && (row.month() == 0 || date.getMonthValue() == row.month())) return date;
        }
        return null;
    }

    private static Revision wikiRevision() throws InterruptedException {
        try {
            JsonObject payload = parse(get(WIKI_REVISIONS).body());
            JsonArray pages = array(payload.getAsJsonObject("query").get("pages"));
            JsonArray revisions = array(pages.get(0).getAsJsonObject().get("revisions"));
            JsonObject revision = revisions.get(0).getAsJsonObject();
            long id = Long.parseLong(scalar(revision.get("revid")));
            return id > 0 ? new Revision(id, Instant.parse(scalar(revision.get("timestamp")))) : null;
        } catch (IOException | RuntimeException ex) {
            // Full ISO dates still work if the revision API is unavailable.
            return null;
        }
    }

    private static JsonObject parse(String body) throws IOException {
        try (JsonReader reader = new JsonReader(new StringReader(body))) {
            reader.setLenient(false);
            JsonObject root = readJson(reader, 0).getAsJsonObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException();
            return root;
        } catch (IOException | RuntimeException ex) {
            throw new IOException("Invalid live feed JSON");
        }
    }

    private static JsonElement readJson(JsonReader reader, int depth) throws IOException {
        if (depth > 32) throw new IOException();
        return switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                JsonObject object = new JsonObject();
                reader.beginObject();
                while (reader.hasNext()) {
                    String name = reader.nextName();
                    if (object.has(name)) throw new IOException();
                    object.add(name, readJson(reader, depth + 1));
                }
                reader.endObject();
                yield object;
            }
            case BEGIN_ARRAY -> {
                JsonArray array = new JsonArray();
                reader.beginArray();
                while (reader.hasNext()) array.add(readJson(reader, depth + 1));
                reader.endArray();
                yield array;
            }
            // Feed fields accept numeric scalars as text. Preserve them without rounding.
            case NUMBER, STRING -> new JsonPrimitive(reader.nextString());
            case BOOLEAN -> new JsonPrimitive(reader.nextBoolean());
            case NULL -> {
                reader.nextNull();
                yield JsonNull.INSTANCE;
            }
            default -> throw new IOException();
        };
    }

    private static JsonArray array(JsonElement value) {
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : null;
    }

    private static String scalar(JsonElement value) {
        return value != null && value.isJsonPrimitive() && !value.getAsJsonPrimitive().isBoolean() ? value.getAsString() : "";
    }

    private static String clean(String value, int limit) {
        StringBuilder out = new StringBuilder();
        MC_FORMAT.matcher(value).replaceAll("").codePoints().filter(ch -> ch != '§').forEach(ch -> {
            int kind = Character.getType(ch);
            if (ch == '\t' || ch == '\n' || ch == '\r' || kind == Character.LINE_SEPARATOR
                    || kind == Character.PARAGRAPH_SEPARATOR) out.append(' ');
            else if (kind != Character.CONTROL && kind != Character.FORMAT && kind != Character.SURROGATE) out.appendCodePoint(ch);
        });
        String text = out.toString().strip();
        return text.substring(0, text.offsetByCodePoints(0, Math.min(limit, text.codePointCount(0, text.length())))).stripTrailing();
    }

    private static URI source(String url) {
        try {
            if (url == null || url.length() > 2048) throw new IllegalArgumentException();
            URI uri = URI.create(url.strip());
            if (uri.getRawFragment()!=null || uri.getRawPath()==null) throw new IllegalArgumentException();
            String host = host(uri);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null || uri.getPort() == 0
                    || uri.getPort() > 65535 || host.length() > 253) throw new IllegalArgumentException();
            if (host.indexOf(':') >= 0 || V4.matcher(host).matches()) {
                // These forms are numeric literals, so no DNS is used here.
                InetAddress ip = InetAddress.getByName(host);
                if (!isPublic(ip) || NetworkInterface.getByInetAddress(ip) != null) throw new IllegalArgumentException();
            } else if (!DOMAIN.matcher(host).matches() || NUMERIC_HOST.matcher(host).matches()
                    || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal")
                    || host.endsWith(".lan") || host.endsWith(".home") || host.endsWith(".home.arpa")
                    || host.endsWith(".test") || host.endsWith(".invalid") || host.endsWith(".onion")) {
                throw new IllegalArgumentException();
            }
            return uri;
        } catch (IOException | IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid HTTPS schedule source");
        }
    }

    private static String host(URI uri) {
        String host = uri.getHost();
        if (host == null || host.indexOf('%') >= 0) throw new IllegalArgumentException();
        if (host.startsWith("[")) host = host.substring(1, host.length() - 1);
        return host.toLowerCase(Locale.ROOT);
    }

    static String schedulePage(String url) {
        URI uri = source(url);
        return isWikiSchedule(uri) ? LiveSettings.WIKI : uri.toASCIIString();
    }

    private static boolean isWikiSchedule(URI uri) {
        if (!WIKI_HOST.equals(host(uri)) || (uri.getPort() != -1 && uri.getPort() != 443)) return false;
        String path = uri.getPath();
        if (path.equals("/wiki/" + WIKI_PAGE) || path.equals("/wiki/" + WIKI_PAGE + "/Data")) return true;
        if (!path.equals("/index.php") || uri.getRawQuery() == null) return false;
        for (String param : uri.getRawQuery().split("&")) {
            if (param.startsWith("title=")) {
                String title = URLDecoder.decode(param.substring(6), StandardCharsets.UTF_8);
                return title.equals(WIKI_PAGE) || title.equals(WIKI_PAGE + "/Data");
            }
        }
        return false;
    }

    private static Thread daemon(Runnable task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        return thread;
    }

    private static boolean isPublic(InetAddress ip) {
        byte[] bytes = ip.getAddress();
        int a = bytes[0] & 255, b = bytes[1] & 255, c = bytes[2] & 255;
        if (ip.isAnyLocalAddress() || ip.isLoopbackAddress() || ip.isLinkLocalAddress()
                || ip.isSiteLocalAddress() || ip.isMulticastAddress()) return false;
        if (bytes.length == 4) {
            return !(a == 0 || a == 10 || a == 127 || a >= 224 || (a == 100 && b >= 64 && b <= 127)
                    || (a == 169 && b == 254) || (a == 172 && b >= 16 && b <= 31)
                    || (a == 192 && (b == 168 || (b == 0 && (c == 0 || c == 2)) || (b == 88 && c == 99)))
                    || (a == 198 && (b == 18 || b == 19 || (b == 51 && c == 100)))
                    || (a == 203 && b == 0 && c == 113));
        }
        return (a & 0xe0) == 0x20 && !(a == 0x20 && (b == 2
                || (b == 1 && (c < 2 || (c == 0x0d && (bytes[3] & 255) == 0xb8)))))
                && !(a == 0x3f && b == 0xff && (c & 0xf0) == 0);
    }

    private static InetAddress[] resolve(String host) throws IOException, InterruptedException {
        try {
            var future = DNS.submit(() -> InetAddress.getAllByName(host));
            try {
                return future.get(3, TimeUnit.SECONDS);
            } finally {
                future.cancel(true);
                DNS.purge();
            }
        } catch (InterruptedException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IOException("Live feed DNS lookup failed");
        }
    }

    private static Response get(URI uri) throws IOException, InterruptedException {
        try {
            String host = host(uri);
            int port = uri.getPort() == -1 ? 443 : uri.getPort();
            InetAddress[] addresses = resolve(host);
            for (InetAddress ip : addresses) {
                if (!isPublic(ip) || NetworkInterface.getByInetAddress(ip) != null) {
                    throw new IOException("Non-public live feed destination");
                }
            }
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
            for (InetAddress ip : addresses) {
                try (Socket socket = new Socket(Proxy.NO_PROXY)) {
                    long remaining = deadline - System.nanoTime();
                    if (remaining <= 0) break;
                    var timeout = DEADLINES.schedule(() -> {
                        try {
                            socket.close();
                        } catch (IOException ignored) {}
                    }, remaining, TimeUnit.NANOSECONDS);
                    try {
                        try {
                            socket.connect(new InetSocketAddress(ip, port), 2_000);
                        } catch (IOException ex) {
                            continue;
                        }
                        // Connect to the exact checked address; retain the original host for SNI/cert verification.
                        socket.setSoTimeout(4_000);
                        SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
                        try (SSLSocket tls = (SSLSocket) factory.createSocket(socket, host, port, true)) {
                            SSLParameters parameters = tls.getSSLParameters();
                            parameters.setEndpointIdentificationAlgorithm("HTTPS");
                            if (host.indexOf(':') < 0 && !V4.matcher(host).matches()) {
                                parameters.setServerNames(List.of(new SNIHostName(host)));
                            }
                            tls.setSSLParameters(parameters);
                            tls.startHandshake();
                            URI ascii = URI.create(uri.toASCIIString());
                            String target = ascii.getRawPath();
                            if (target.isEmpty()) target = "/";
                            target += ascii.getRawQuery() == null ? "" : "?" + ascii.getRawQuery();
                            String authority = host.indexOf(':') < 0 ? host : "[" + host + "]";
                            if (port != 443) authority += ":" + port;
                            String request = "GET " + target + " HTTP/1.1\r\nHost: " + authority
                                    + "\r\nUser-Agent: KuonRei-LiveFeed/1.0\r\nAccept: application/json, text/plain, text/x-wiki, */*"
                                    + "\r\nAccept-Encoding: identity\r\nConnection: close\r\n\r\n";
                            tls.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
                            tls.getOutputStream().flush();
                            return read(new BufferedInputStream(tls.getInputStream()));
                        }
                    } finally {
                        timeout.cancel(false);
                    }
                }
            }
        } catch (IOException | RuntimeException ex) {
            // Do not propagate provider exceptions, which may contain user URL or request details.
            throw new IOException("Live feed HTTPS request failed");
        }
        throw new IOException("Live feed HTTPS connection failed");
    }

    private static Response read(InputStream input) throws IOException {
        Wire wire = new Wire(input);
        if (!wire.line().matches("HTTP/1\\.[01] 200(?: .*)?")) throw new IOException("Unexpected feed status");
        Map<String, String> headers = new HashMap<>();
        for (String line; !(line = wire.line()).isEmpty();) {
            if (wire.count > 32 * 1024) throw new IOException("Feed headers too large");
            int colon = line.indexOf(':');
            if (colon < 1) throw new IOException("Invalid feed headers");
            String name = line.substring(0, colon).toLowerCase(Locale.ROOT);
            if (!name.matches("[a-z0-9!#$%&'*+.^_`|~-]+")) throw new IOException("Invalid feed header name");
            if (name.equals("content-length") || name.equals("transfer-encoding") || name.equals("content-encoding")
                    || name.equals("last-modified")) {
                if (headers.putIfAbsent(name, line.substring(colon + 1).strip()) != null) {
                    throw new IOException("Duplicate feed header");
                }
            }
        }
        if (!headers.getOrDefault("content-encoding", "identity").equalsIgnoreCase("identity")) {
            throw new IOException("Unexpected feed content encoding");
        }
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        String transfer = headers.get("transfer-encoding"), length = headers.get("content-length");
        if (transfer != null) {
            if (!transfer.equalsIgnoreCase("chunked") || length != null) throw new IOException("Invalid feed framing");
            while (true) {
                String line = wire.line();
                int semi = line.indexOf(';');
                String size = semi < 0 ? line : line.substring(0, semi);
                if (!HEX.matcher(size).matches()) throw new IOException("Invalid feed chunk");
                long count = Long.parseLong(size, 16);
                if (count == 0) {
                    while (!wire.line().isEmpty()) { /* Discard trailers. */ }
                    break;
                }
                wire.copy(body, count);
                if (!wire.line().isEmpty()) throw new IOException("Invalid feed chunk ending");
            }
        } else if (length != null) {
            if (!DECIMAL.matcher(length).matches()) throw new IOException("Invalid feed length");
            wire.copy(body, Long.parseLong(length));
        } else {
            for (int ch; (ch = wire.read()) != -1;) {
                if (body.size() >= MAX_BODY) throw new IOException("Feed body too large");
                body.write(ch);
            }
        }
        Instant modified = null;
        if (headers.containsKey("last-modified")) {
            try {
                modified = ZonedDateTime.parse(headers.get("last-modified"), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
            } catch (DateTimeException ignored) {}
        }
        String json = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(body.toByteArray())).toString();
        return new Response(json, modified);
    }

    private static final class Wire {
        private final InputStream input;
        private int count;

        private Wire(InputStream input) {
            this.input = input;
        }

        private int read() throws IOException {
            int ch = input.read();
            if (ch >= 0 && ++count > MAX_WIRE) throw new IOException("Feed response too large");
            return ch;
        }

        private String line() throws IOException {
            StringBuilder out = new StringBuilder();
            for (int ch; (ch = read()) >= 0;) {
                if (ch == '\r' && read() == '\n') return out.toString();
                if ((ch < 32 && ch != '\t') || ch == 127 || out.length() == MAX_LINE) break;
                out.append((char) ch);
            }
            throw new IOException("Invalid feed line ending or length");
        }

        private void copy(ByteArrayOutputStream out, long size) throws IOException {
            if (size > MAX_BODY - out.size()) throw new IOException("Feed body too large");
            for (long i = 0; i < size; i++) {
                int ch = read();
                if (ch < 0) throw new IOException("Truncated feed body");
                out.write(ch);
            }
        }
    }
}
