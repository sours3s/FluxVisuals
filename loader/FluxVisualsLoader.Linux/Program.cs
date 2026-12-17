using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Text;
using FluxVisualsLoader.Core;

namespace FluxVisualsLoader;

internal static class Program
{
    private const string Gtk = "libgtk-3.so.0";
    private const string GObject = "libgobject-2.0.so.0";
    private const string GLib = "libglib-2.0.so.0";
    private const string WebKit = "libwebkit2gtk-4.1.so.0";
    private const string JavaScriptCore = "libjavascriptcoregtk-4.1.so.0";

    private static readonly GtkSignalHandler WindowDestroyHandler = OnWindowDestroy;
    private static readonly GtkSignalHandler BridgeHandler = OnBridgeMessage;
    private static readonly IdleHandler IdleCallback = RunIdleAction;
    private static GtkPlatformWindow? _platformWindow;
    private static CoreBackend? _backend;

    [STAThread]
    public static void Main(string[] args)
    {
        GtkNative.gtk_init(IntPtr.Zero, IntPtr.Zero);

        string webDir = Path.Combine(AppContext.BaseDirectory, "Web");
        string indexPath = Path.Combine(webDir, "index.html");
        if (!File.Exists(indexPath))
            throw new FileNotFoundException("Не найдена папка Web лаунчера.", indexPath);

        IntPtr window = GtkNative.gtk_window_new(0);
        GtkNative.gtk_window_set_title(window, "FluxVisuals");
        GtkNative.gtk_window_set_default_size(window, 1200, 720);

        IntPtr webView = WebKitNative.webkit_web_view_new();
        if (webView == IntPtr.Zero)
            throw new InvalidOperationException("WebKitGTK 4.1 не смог создать WebView.");

        IntPtr manager = WebKitNative.webkit_web_view_get_user_content_manager(webView);
        if (manager != IntPtr.Zero)
        {
            WebKitNative.webkit_user_content_manager_register_script_message_handler(manager, "backend");
            WebKitNative.webkit_user_content_manager_add_script(manager,
                WebKitNative.webkit_user_script_new(
                    "window.chrome = window.chrome || {}; window.chrome.webview = { " +
                    "postMessage: function(value) { window.webkit.messageHandlers.backend.postMessage(JSON.stringify(value)); }, " +
                    "addEventListener: function(name, callback) { window.addEventListener(name, callback); } };",
                    0, 0, IntPtr.Zero, IntPtr.Zero));
            GObjectNative.g_signal_connect_data(manager, "script-message-received::backend", BridgeHandler, IntPtr.Zero, IntPtr.Zero, 0);
        }

        _platformWindow = new GtkPlatformWindow(window, webView);
        _backend = new CoreBackend(_platformWindow);

        GObjectNative.g_signal_connect_data(window, "destroy", WindowDestroyHandler, IntPtr.Zero, IntPtr.Zero, 0);
        GtkNative.gtk_container_add(window, webView);
        WebKitNative.webkit_web_view_load_uri(webView, new Uri(indexPath).AbsoluteUri);
        GtkNative.gtk_widget_show_all(window);
        _ = _backend.Handle("{\"cmd\":\"getState\"}");
        _ = CheckForUpdatesAsync();
        GtkNative.gtk_main();
    }

    /// <summary>
    /// Автообновление Linux-лоадера: проверяем GitHub через AuthServer, скачиваем tar.gz
    /// и запускаем скрытый updater-linux.sh (он заменит файлы после выхода процесса).
    /// Ошибки сети не блокируют запуск лоадера.
    /// </summary>
    private static async Task CheckForUpdatesAsync()
    {
        try
        {
            var cfg = AppConfig.Load();
            if (!cfg.UpdateCheckEnabled) return;

            var update = await UpdateService.CheckAsync(cfg.AuthServerUrl);
            if (update == null) return;

            string extension = update.DownloadUrl.EndsWith(".tar.gz", StringComparison.OrdinalIgnoreCase)
                ? ".tar.gz"
                : "";
            string newPath = Path.Combine(UpdateService.UpdateDir, "FluxVisualsLoader.update" + extension);

            LauncherLog.Info($"Linux loader update {update.Version} available: {update.DownloadUrl}");
            await UpdateService.DownloadAsync(update.DownloadUrl, newPath, null);

            string currentExe = Environment.ProcessPath ??
                                Path.Combine(AppContext.BaseDirectory, "FluxVisualsLoader.Linux");
            UpdateService.ApplyAndRestart(currentExe, newPath);
            Environment.Exit(0);
        }
        catch (Exception ex)
        {
            LauncherLog.Warn($"Linux update flow error: {ex.Message}");
        }
    }

    private static void OnWindowDestroy(IntPtr instance, IntPtr args, IntPtr userData)
        => GtkNative.gtk_main_quit();

    private static void OnBridgeMessage(IntPtr instance, IntPtr result, IntPtr userData)
    {
        try
        {
            IntPtr jsValue = WebKitNative.webkit_javascript_result_get_js_value(result);
            IntPtr raw = JavaScriptCoreNative.jsc_value_to_string(jsValue);
            string? message = Marshal.PtrToStringUTF8(raw);
            if (!string.IsNullOrWhiteSpace(message) && _backend != null)
                _ = _backend.Handle(message);
            GLibNative.g_free(raw);
        }
        catch (Exception ex)
        {
            LauncherLog.Error($"Linux WebView bridge error: {ex}");
        }
    }

    private static int RunIdleAction(IntPtr data)
    {
        try { GtkPlatformWindow.RunPendingAction(); }
        catch (Exception ex) { LauncherLog.Error($"GTK dispatch error: {ex}"); }
        return 0;
    }

    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    private delegate void GtkSignalHandler(IntPtr instance, IntPtr args, IntPtr userData);

    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    private delegate int IdleHandler(IntPtr data);

    private sealed class GtkPlatformWindow(IntPtr window, IntPtr webView) : IPlatformWindow
    {
        private static readonly Queue<Action> Pending = new();
        private static readonly object PendingLock = new();

        public static void RunPendingAction()
        {
            Action? action = null;
            lock (PendingLock)
                if (Pending.Count > 0) action = Pending.Dequeue();
            action?.Invoke();
        }

        public string? PickFolder()
            => RunPicker("zenity", "--file-selection", "--directory", "--title=Выберите папку")
               ?? RunPicker("kdialog", "--getexistingdirectory", Environment.GetFolderPath(Environment.SpecialFolder.UserProfile));

        public string? PickJava()
            => RunPicker("zenity", "--file-selection", "--title=Выберите Java", "--file-filter=Java | java")
               ?? RunPicker("kdialog", "--getopenfilename", "/usr/bin/java", "Java executable (java)");

        public string? PickAddFile(string type, string? initialDir, string mode)
        {
            if (mode == "folder")
                return RunPicker("zenity", "--file-selection", "--directory", "--title=Выберите папку")
                       ?? RunPicker("kdialog", "--getexistingdirectory", initialDir ?? Environment.GetFolderPath(Environment.SpecialFolder.UserProfile));

            string filter = type switch
            {
                "shader" or "resourcepack" => "*.zip *.mcpack",
                "modpack" => "*.mrpack *.zip",
                _ => "*.jar"
            };
            return RunPicker("zenity", "--file-selection", "--title=Выберите файл", $"--file-filter=Files | {filter}")
                   ?? RunPicker("kdialog", "--getopenfilename", initialDir ?? Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), filter);
        }

        private static string? RunPicker(string program, params string[] arguments)
        {
            try
            {
                var start = new ProcessStartInfo(program) { UseShellExecute = false, RedirectStandardOutput = true, RedirectStandardError = true };
                foreach (string argument in arguments) start.ArgumentList.Add(argument);
                using var process = Process.Start(start);
                if (process == null) return null;
                string output = process.StandardOutput.ReadToEnd().Trim();
                process.WaitForExit(60_000);
                return process.ExitCode == 0 && !string.IsNullOrWhiteSpace(output) ? output : null;
            }
            catch { return null; }
        }

        public void OpenPath(string path, bool selectFile = false)
        {
            string target = selectFile ? Path.GetDirectoryName(path) ?? path : path;
            Process.Start(new ProcessStartInfo("xdg-open") { ArgumentList = { target }, UseShellExecute = false });
        }

        public void OpenUrl(string url)
            => Process.Start(new ProcessStartInfo(url) { UseShellExecute = true });

        public void PostToWeb(string json)
        {
            string escaped = System.Text.Json.JsonSerializer.Serialize(json);
            WebKitNative.webkit_web_view_run_javascript(webView,
                $"window.dispatchEvent(new MessageEvent('message', {{ data: JSON.parse({escaped}) }}));",
                IntPtr.Zero, IntPtr.Zero, IntPtr.Zero);
        }

        public void Minimize() => GtkNative.gtk_window_iconify(window);
        public void ToggleMaximize()
        {
            if (GtkNative.gtk_window_is_maximized(window) != 0) GtkNative.gtk_window_unmaximize(window);
            else GtkNative.gtk_window_maximize(window);
        }
        public void Close() => GtkNative.gtk_widget_destroy(window);
        public void Drag()
        {
            GtkNative.gtk_window_begin_move_drag(window, 1, 0, 0, 0);
        }

        public void Invoke(Action action)
        {
            lock (PendingLock) Pending.Enqueue(action);
            GLibNative.g_idle_add(IdleCallback, IntPtr.Zero);
        }
    }

    private static class GtkNative
    {
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern void gtk_init(IntPtr argc, IntPtr argv);
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern IntPtr gtk_window_new(int type);
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern void gtk_window_set_title(IntPtr window, [MarshalAs(UnmanagedType.LPUTF8Str)] string title);
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern void gtk_window_set_default_size(IntPtr window, int width, int height);
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern void gtk_window_iconify(IntPtr window);
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern void gtk_window_begin_move_drag(IntPtr window, int button, int rootX, int rootY, uint timestamp);
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern void gtk_window_maximize(IntPtr window);
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern void gtk_window_unmaximize(IntPtr window);
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern int gtk_window_is_maximized(IntPtr window);
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern void gtk_container_add(IntPtr container, IntPtr widget);
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern void gtk_widget_show_all(IntPtr widget);
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern void gtk_widget_destroy(IntPtr widget);
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern void gtk_main();
        [DllImport(Gtk, CallingConvention = CallingConvention.Cdecl)] internal static extern void gtk_main_quit();
    }

    private static class WebKitNative
    {
        [DllImport(WebKit, CallingConvention = CallingConvention.Cdecl)] internal static extern IntPtr webkit_web_view_new();
        [DllImport(WebKit, CallingConvention = CallingConvention.Cdecl)] internal static extern IntPtr webkit_web_view_get_user_content_manager(IntPtr webView);
        [DllImport(WebKit, CallingConvention = CallingConvention.Cdecl)] internal static extern void webkit_web_view_load_uri(IntPtr webView, [MarshalAs(UnmanagedType.LPUTF8Str)] string uri);
        [DllImport(WebKit, CallingConvention = CallingConvention.Cdecl)] internal static extern void webkit_web_view_run_javascript(IntPtr webView, [MarshalAs(UnmanagedType.LPUTF8Str)] string script, IntPtr cancellable, IntPtr callback, IntPtr userData);
        [DllImport(WebKit, CallingConvention = CallingConvention.Cdecl)] internal static extern void webkit_user_content_manager_register_script_message_handler(IntPtr manager, [MarshalAs(UnmanagedType.LPUTF8Str)] string name);
        [DllImport(WebKit, CallingConvention = CallingConvention.Cdecl)] internal static extern void webkit_user_content_manager_add_script(IntPtr manager, IntPtr script);
        [DllImport(WebKit, CallingConvention = CallingConvention.Cdecl)] internal static extern IntPtr webkit_user_script_new([MarshalAs(UnmanagedType.LPUTF8Str)] string source, int injectedFrames, int injectionTime, IntPtr allowList, IntPtr blockList);
        [DllImport(WebKit, CallingConvention = CallingConvention.Cdecl)] internal static extern IntPtr webkit_javascript_result_get_js_value(IntPtr result);
    }

    private static class GObjectNative
    {
        [DllImport(GObject, CallingConvention = CallingConvention.Cdecl)] internal static extern ulong g_signal_connect_data(IntPtr instance, [MarshalAs(UnmanagedType.LPUTF8Str)] string signal, GtkSignalHandler handler, IntPtr data, IntPtr destroyData, int flags);
    }

    private static class GLibNative
    {
        [DllImport(GLib, CallingConvention = CallingConvention.Cdecl)] internal static extern uint g_idle_add(IdleHandler handler, IntPtr data);
        [DllImport(GLib, CallingConvention = CallingConvention.Cdecl)] internal static extern void g_free(IntPtr memory);
    }

    private static class JavaScriptCoreNative
    {
        [DllImport(JavaScriptCore, CallingConvention = CallingConvention.Cdecl)] internal static extern IntPtr jsc_value_to_string(IntPtr value);
    }
}
