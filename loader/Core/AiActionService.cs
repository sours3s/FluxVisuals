using System.Text.Json;
using System.Text.Json.Serialization;

namespace FluxVisualsLoader.Core;

/// <summary>Предложение Catal, которое лаунчер выполняет только после подтверждения.</summary>
public sealed class AiAction
{
    [JsonPropertyName("id")] public string Id { get; set; } = "";
    [JsonPropertyName("type")] public string Type { get; set; } = "";
    [JsonPropertyName("path")] public string Path { get; set; } = "";
    [JsonPropertyName("label")] public string Label { get; set; } = "";
    [JsonPropertyName("enable")] public bool? Enable { get; set; }
}

/// <summary>
/// Второй рубеж безопасности после сервера: даже если ответ подменён, лаунчер
/// допускает только whitelist типов и пути строго внутри папки игры.
/// </summary>
public static class AiActionService
{
    private static readonly string[] AllowedFolders = { "mods", "resourcepacks", "shaderpacks" };
    private static readonly JsonSerializerOptions JsonOpts = new(JsonSerializerDefaults.Web);

    public static List<AiAction> Parse(JsonElement element)
    {
        if (element.ValueKind != JsonValueKind.Array) return new();
        try
        {
            var actions = JsonSerializer.Deserialize<List<AiAction>>(element.GetRawText(), JsonOpts) ?? new();
            return actions.Where(a => IsAllowedType(a.Type)).Take(3).ToList();
        }
        catch
        {
            return new();
        }
    }

    public static bool IsAllowedType(string? type) =>
        type is "toggle_mod" or "remove_mod" or "open_folder";

    public static string? FolderKey(string path)
    {
        string value = (path ?? "").Trim().Trim('/', '\\');
        return AllowedFolders.Any(f => string.Equals(f, value, StringComparison.OrdinalIgnoreCase))
            ? value.ToLowerInvariant()
            : null;
    }

    /// <summary>Проверяет файловый путь и возвращает абсолютный путь внутри GameDir.</summary>
    public static bool TryResolveFile(AppConfig cfg, AiAction action, out string fullPath, out string error)
    {
        fullPath = "";
        error = "";
        if (string.IsNullOrWhiteSpace(cfg.GameDir))
        {
            error = "Папка игры не задана.";
            return false;
        }

        string relative = (action.Path ?? "").Trim().Replace('/', Path.DirectorySeparatorChar);
        string[] parts = relative.Split(Path.DirectorySeparatorChar, StringSplitOptions.RemoveEmptyEntries);
        if (relative.Length == 0 || Path.IsPathRooted(relative) || relative.Contains(':')
            || parts.Length != 2
            || !AllowedFolders.Any(f => string.Equals(f, parts[0], StringComparison.OrdinalIgnoreCase))
            || parts.Any(p => p == "." || p == "..")
            || parts[1].IndexOfAny(Path.GetInvalidFileNameChars()) >= 0)
        {
            error = "Catal предложил путь вне разрешённых папок игры.";
            return false;
        }

        string root = Path.GetFullPath(cfg.GameDir).TrimEnd(Path.DirectorySeparatorChar);
        string candidate = Path.GetFullPath(Path.Combine(root, relative));
        if (!candidate.StartsWith(root + Path.DirectorySeparatorChar, StringComparison.OrdinalIgnoreCase))
        {
            error = "Путь выходит за пределы папки игры.";
            return false;
        }

        try
        {
            if ((File.Exists(candidate) || Directory.Exists(candidate))
                && (File.GetAttributes(candidate) & FileAttributes.ReparsePoint) != 0)
            {
                error = "Символические ссылки и junction не разрешены.";
                return false;
            }
        }
        catch
        {
            error = "Не удалось проверить путь.";
            return false;
        }

        fullPath = candidate;
        return true;
    }
}
