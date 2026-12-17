package ru.fluxvisuals.discord;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Клиент Discord Rich Presence по IPC.
 *
 * Windows: named pipe {@code \\.\pipe\discord-ipc-N}.
 * Linux/macOS: Unix domain socket {@code discord-ipc-N} в XDG_RUNTIME_DIR, /run/user/<uid>,
 * /tmp и каталогах Snap/Flatpak Discord.
 *
 * Полностью WRITE-ONLY: шлём handshake + SET_ACTIVITY и не читаем ответы.
 * Никаких читающих потоков — значит close() из главного потока никогда не
 * заблокируется (это и был фриз майнкрафта при выключении модуля).
 *
 * Заменяет старую нативную discord-rpc.dll: та не умела кнопки, а Java-структура
 * была под патченную версию — поля не совпадали и кнопка не доходила до Discord.
 */
public final class DiscordIpc {
   public static final String APP_ID = "1574475160218763274";
   public static final String DISCORD_SERVER_URL = "https://discord.gg/C7XtrV2CaT";

   private static final int OP_HANDSHAKE = 0;
   private static final int OP_FRAME = 1;

   private final AtomicBoolean connected = new AtomicBoolean(false);
   private final AtomicBoolean connecting = new AtomicBoolean(false);
   private final AtomicLong nonce = new AtomicLong(0);
   private volatile Transport pipe;

   public boolean isConnected() {
      return connected.get();
   }

   /** Вызывается ТОЛЬКО из фонового потока (никогда не из рендер-потока). */
   public void connect() {
      if (connected.get() || !connecting.compareAndSet(false, true)) {
         return;
      }
      try {
         String os = System.getProperty("os.name", "").toLowerCase();
         if (os.contains("win")) {
            connectWindows();
         } else {
            connectUnix();
         }
      } finally {
         connecting.set(false);
      }
   }

   private void connectWindows() {
      for (int i = 0; i < 10; i++) { // Discord создаёт discord-ipc-0..9
         try {
            RandomAccessFile f = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
            Transport t = new FileTransport(f);
            send(t, OP_HANDSHAKE, "{\"v\":1,\"client_id\":\"" + APP_ID + "\"}");
            pipe = t;
            connected.set(true);
            return;
         } catch (IOException e) {
            // канал не открыт (Discord не запущен) — пробуем следующий
         }
      }
   }

   private void connectUnix() {
      String handshake = "{\"v\":1,\"client_id\":\"" + APP_ID + "\"}";
      for (Path base : socketBases()) {
         for (int i = 0; i < 10; i++) { // Discord создаёт discord-ipc-0..9
            Path path = base.resolve("discord-ipc-" + i);
            if (!Files.exists(path)) continue;
            try {
               SocketChannel channel = SocketChannel.open(UnixDomainSocketAddress.of(path));
               Transport t = new SocketTransport(channel);
               send(t, OP_HANDSHAKE, handshake);
               pipe = t;
               connected.set(true);
               return;
            } catch (IOException | RuntimeException e) {
               // сокет есть, но подключиться не вышло (старый/чужой канал) — пробуем следующий
            }
         }
      }
   }

   /**
    * Куда Discord кладёт IPC-сокеты на Linux. Порядок важен: сначала "родной"
    * XDG_RUNTIME_DIR, затем snap/flatpak-песочницы, потом /tmp.
    */
   private static List<Path> socketBases() {
      Set<Path> bases = new LinkedHashSet<>();
      String xdg = blankToNull(System.getenv("XDG_RUNTIME_DIR"));
      if (xdg != null) {
         bases.add(Paths.get(xdg));
         bases.add(Paths.get(xdg, "snap.discord"));
         bases.add(Paths.get(xdg, "app", "com.discordapp.Discord"));
      }

      String uid = blankToNull(System.getenv("UID"));
      if (uid == null && Files.exists(Paths.get("/proc/self/status"))) {
         uid = readUidFromProc();
      }
      if (uid != null) {
         Path runUser = Paths.get("/run/user", uid);
         bases.add(runUser);
         bases.add(runUser.resolve("snap.discord"));
         bases.add(runUser.resolve("app/com.discordapp.Discord"));
      }

      String tmp = blankToNull(System.getenv("TMPDIR"));
      if (tmp != null) bases.add(Paths.get(tmp));
      bases.add(Paths.get(System.getProperty("java.io.tmpdir", "/tmp")));
      bases.add(Paths.get("/tmp"));

      return new ArrayList<>(bases);
   }

   private static String readUidFromProc() {
      try {
         for (String line : Files.readAllLines(Paths.get("/proc/self/status"))) {
            if (line.startsWith("Uid:")) {
               String[] parts = line.trim().split("\\s+");
               if (parts.length > 1) return parts[1];
            }
         }
      } catch (IOException ignored) {
      }
      return null;
   }

   private static String blankToNull(String s) {
      return s == null || s.isBlank() ? null : s;
   }

   public void updatePresence(String state, String details, long startTimestamp,
                              String largeImage, String largeText, String smallImage, String smallText) {
      Transport f = pipe;
      if (f == null || !connected.get()) {
         return;
      }
      StringBuilder activity = new StringBuilder("{");
      boolean first = true;
      if (state != null) {
         activity.append("\"state\":").append(q(state));
         first = false;
      }
      if (details != null) {
         if (!first) activity.append(',');
         activity.append("\"details\":").append(q(details));
         first = false;
      }
      if (!first) activity.append(',');
      activity.append("\"timestamps\":{\"start\":").append(startTimestamp).append("},");
      activity.append("\"assets\":{\"large_image\":").append(q(orDefault(largeImage, "flux_logo")))
         .append(",\"large_text\":").append(q(orDefault(largeText, "Build: Free")))
         .append(",\"small_image\":").append(q(orDefault(smallImage, "flux_icon")))
         .append(",\"small_text\":").append(q(orDefault(smallText, "FluxVisuals")))
         .append("},");
      activity.append("\"buttons\":[{\"label\":\"Discord\",\"url\":").append(q(DISCORD_SERVER_URL)).append("}]");
      activity.append('}');

      String payload = "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + ProcessHandle.current().pid()
         + ",\"activity\":" + activity + "},\"nonce\":" + q("nv" + nonce.incrementAndGet()) + "}";
      try {
         send(f, OP_FRAME, payload);
      } catch (IOException e) {
         disconnect(); // Discord закрыл канал — переподключимся позже
      }
   }

   private static String orDefault(String value, String fallback) {
      return value == null || value.isBlank() ? fallback : value;
   }

   /** Безопасно из любого потока: ничего не читает, поэтому close() не блокирует. */
   public void shutdown() {
      connected.set(false);
      connecting.set(false);
      closePipe();
   }

   private void disconnect() {
      connected.set(false);
      closePipe();
   }

   private void closePipe() {
      Transport f = pipe;
      pipe = null;
      if (f != null) {
         try {
            f.close();
         } catch (IOException ignored) {
         }
      }
   }

   private static void send(Transport t, int opcode, String json) throws IOException {
      byte[] payload = json.getBytes(StandardCharsets.UTF_8);
      byte[] header = ByteBuffer.allocate(8)
         .order(ByteOrder.LITTLE_ENDIAN)
         .putInt(opcode)
         .putInt(payload.length)
         .array();
      t.write(header);
      t.write(payload);
   }

   private interface Transport extends AutoCloseable {
      void write(byte[] data) throws IOException;

      @Override
      void close() throws IOException;
   }

   private static final class FileTransport implements Transport {
      private final RandomAccessFile file;

      private FileTransport(RandomAccessFile file) {
         this.file = file;
      }

      @Override
      public void write(byte[] data) throws IOException {
         file.write(data);
      }

      @Override
      public void close() throws IOException {
         file.close();
      }
   }

   private static final class SocketTransport implements Transport {
      private final SocketChannel channel;

      private SocketTransport(SocketChannel channel) {
         this.channel = channel;
      }

      @Override
      public void write(byte[] data) throws IOException {
         ByteBuffer buffer = ByteBuffer.wrap(data);
         while (buffer.hasRemaining()) {
            channel.write(buffer);
         }
      }

      @Override
      public void close() throws IOException {
         channel.close();
      }
   }

   private static String q(String s) {
      if (s == null) {
         return "null";
      }
      StringBuilder sb = new StringBuilder("\"");
      for (char c : s.toCharArray()) {
         switch (c) {
            case '"':
               sb.append("\\\"");
               break;
            case '\\':
               sb.append("\\\\");
               break;
            case '\n':
               sb.append("\\n");
               break;
            case '\r':
               sb.append("\\r");
               break;
            case '\t':
               sb.append("\\t");
               break;
            default:
               sb.append(c);
         }
      }
      return sb.append('"').toString();
   }
}
