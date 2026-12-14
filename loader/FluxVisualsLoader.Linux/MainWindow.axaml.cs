using Avalonia;
using Avalonia.Controls;
using Avalonia.Controls.ApplicationLifetimes;
using Avalonia.Markup.Xaml;
using Avalonia.Platform.Storage;
using AvaloniaWebView;
using FluxVisualsLoader.Core;
using System.Diagnostics;
using System.Text.Json;
using Avalonia.Input;

namespace FluxVisualsLoader;

public partial class MainWindow : Window, IPlatformWindow
{
    private readonly CoreBackend _backend;

    public MainWindow()
    {
        InitializeComponent();
        _backend = new CoreBackend(this);
        Opened += OnOpened;
    }

    private void InitializeComponent()
        => AvaloniaXamlLoader.Load(this);

    private async void OnOpened(object? sender, EventArgs e)
    {
        var webView = this.FindControl<AvaloniaWebView.WebView>("WebView")!;
        webView.WebMessageReceived += (_, args) =>
            _ = _backend.Handle(args.MessageAsJson ?? args.Message ?? "{}");

        string webDir = Path.Combine(AppContext.BaseDirectory, "Web");
        if (!Directory.Exists(webDir))
            webDir = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "Web");

        webView.Url = new Uri(Path.Combine(webDir, "index.html"));
    }

    public void Invoke(Action action) => Avalonia.Threading.Dispatcher.UIThread.Post(action);
    public void PostToWeb(string json)
    {
        var webView = this.FindControl<AvaloniaWebView.WebView>("WebView");
        webView?.PostWebMessageAsJson(json, webView.Url);
    }

    public void Minimize() => WindowState = WindowState.Minimized;
    public void ToggleMaximize()
        => WindowState = WindowState == WindowState.Maximized ? WindowState.Normal : WindowState.Maximized;
    public new void Close() => base.Close();
    public void Drag()
    {
        // Перемещение выполняется native-обработчиком окна Linux.
        // Вызов BeginMoveDrag требует реальное PointerPressed-событие.
    }

    public string? PickFolder() => PickFolderAsync().GetAwaiter().GetResult();

    private async Task<string?> PickFolderAsync()
    {
        var top = (Application.Current?.ApplicationLifetime as IClassicDesktopStyleApplicationLifetime)?.MainWindow;
        if (top == null) return null;
        var result = await top.StorageProvider.OpenFolderPickerAsync(new FolderPickerOpenOptions
        {
            Title = "Выберите папку",
            AllowMultiple = false
        });
        return result.Count == 1 ? result[0].TryGetLocalPath() : null;
    }

    public string? PickJava() => PickJavaAsync().GetAwaiter().GetResult();

    private async Task<string?> PickJavaAsync()
    {
        var top = (Application.Current?.ApplicationLifetime as IClassicDesktopStyleApplicationLifetime)?.MainWindow;
        if (top == null) return null;
        var result = await top.StorageProvider.OpenFilePickerAsync(new FilePickerOpenOptions
        {
            Title = "Выберите java",
            AllowMultiple = false,
            FileTypeFilter = new[] { new FilePickerFileType("Java executable") { Patterns = new[] { "java", "java.exe" } } }
        });
        return result.Count == 1 ? result[0].TryGetLocalPath() : null;
    }

    public string? PickAddFile(string type, string? initialDir, string mode)
        => PickFileAsync(type).GetAwaiter().GetResult();

    private async Task<string?> PickFileAsync(string type)
    {
        var top = (Application.Current?.ApplicationLifetime as IClassicDesktopStyleApplicationLifetime)?.MainWindow;
        if (top == null) return null;
        var patterns = type switch
        {
            "shader" => new[] { "*.zip", "*.mcpack" },
            "resourcepack" => new[] { "*.zip", "*.mcpack" },
            "modpack" => new[] { "*.mrpack", "*.zip" },
            _ => new[] { "*.jar" }
        };
        var result = await top.StorageProvider.OpenFilePickerAsync(new FilePickerOpenOptions
        {
            Title = "Выберите файл",
            AllowMultiple = false,
            FileTypeFilter = new[] { new FilePickerFileType(type) { Patterns = patterns } }
        });
        return result.Count == 1 ? result[0].TryGetLocalPath() : null;
    }

    public void OpenUrl(string url)
        => Process.Start(new ProcessStartInfo(url) { UseShellExecute = true });

    public void OpenPath(string path, bool selectFile = false)
    {
        string target = selectFile ? Path.GetDirectoryName(path) ?? path : path;
        Process.Start(new ProcessStartInfo("xdg-open") { ArgumentList = { target }, UseShellExecute = false });
    }
}
