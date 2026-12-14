namespace FluxVisualsLoader.Core;

public interface IPlatformWindow
{
    string? PickFolder();
    string? PickJava();
    string? PickAddFile(string type, string? initialDir, string mode);
    void OpenPath(string path, bool selectFile = false);
    void OpenUrl(string url);
    void PostToWeb(string json);
    void Minimize();
    void ToggleMaximize();
    void Close();
    void Drag();
    void Invoke(Action action);
}
