using System.Text.Json;

namespace FluxVisualsLoader.Core;

/// <summary>Пункт списка версий Fabric Loader для UI.</summary>
public sealed record FabricLoaderOption(string Version, bool Stable, bool Supported);

/// <summary>Библиотека загрузчика в формате group:artifact:version и URL maven-репозитория.</summary>
public sealed record FabricLoaderLibrary(string Name, string Url);

/// <summary>Разрешённая версия загрузчика и её зависимости из метаданных Fabric.</summary>
public sealed record FabricLoaderResolution(
    string Version,
    string IntermediaryVersion,
    IReadOnlyList<FabricLoaderLibrary> Libraries);

/// <summary>
/// Работа с версиями Fabric Loader. FluxVisuals 1.1.6 опирается на Fabric API
/// 0.141.6+1.21.11, которому нужен загрузчик не старше 0.17.3. Более новые
/// версии не ограничиваем: если API станет несовместимым, Fabric покажет свою
/// обычную ошибку зависимостей, а лаунчер дополнительно проверит выбор заранее.
/// </summary>
public static class FabricLoaderService
{
    /// <summary>Минимальная версия, на которой работает Fabric API 0.141.6+1.21.11.</summary>
    public const string MinimumVersion = "0.17.3";

    /// <summary>Версия, которая использовалась лаунчером до появления выбора.</summary>
    public const string FallbackVersion = "0.19.3";

    public const string AutoValue = "auto";

    private const string MetaBase = "https://meta.fabricmc.net/v2/versions/loader";
    private const string MavenUrl = "https://maven.fabricmc.net/";

    private static readonly Version MinimumParsed = new(0, 17, 3);
    private static readonly Version ListedFrom = new(0, 15, 0);

    private sealed class LoaderEntry
    {
        public string Version { get; set; } = "";
        public bool Stable { get; set; }
        public string IntermediaryVersion { get; set; } = "";
        public List<FabricLoaderLibrary> Libraries { get; } = new();
    }

    /// <summary>Список версий для выпадающего списка настроек.</summary>
    public static async Task<List<FabricLoaderOption>> GetVersionsAsync(string gameVersion, CancellationToken ct = default)
    {
        var entries = await LoadEntriesAsync(gameVersion, ct);
        return entries
            .Where(e => TryParse(e.Version, out var v) && v >= ListedFrom)
            .Select(e => new FabricLoaderOption(e.Version, e.Stable, IsSupported(e.Version)))
            .ToList();
    }

    /// <summary>
    /// Преобразует выбор из конфига в конкретную версию и зависимости. Если в конфиге
    /// "auto", берём последнюю стабильную совместимую версию; при потере сети —
    /// проверенную 0.19.3. Явно несовместимый выбор отклоняется с понятным текстом.
    /// </summary>
    public static async Task<FabricLoaderResolution> ResolveAsync(
        string gameVersion, string? requested, CancellationToken ct = default)
    {
        bool auto = string.IsNullOrWhiteSpace(requested)
            || requested.Equals(AutoValue, StringComparison.OrdinalIgnoreCase);
        string target = auto ? "" : requested!.Trim();

        if (!auto && !IsSupported(target))
        {
            throw new Exception(
                $"Fabric Loader {target} несовместим с FluxVisuals 1.1.6: требуется {MinimumVersion} или новее " +
                $"(Fabric API 0.141.6+1.21.11). Выберите другую версию в настройках лаунчера.");
        }

        var entries = await LoadEntriesAsync(gameVersion, ct);
        if (entries.Count == 0)
        {
            if (auto || target.Equals(FallbackVersion, StringComparison.OrdinalIgnoreCase))
                return Fallback();
            throw new Exception(
                $"Не удалось проверить Fabric Loader {target}: метаданные Fabric недоступны. " +
                "Проверьте соединение или выберите 0.19.3.");
        }

        LoaderEntry entry;
        if (auto)
        {
            entry = entries.FirstOrDefault(e => e.Stable && IsSupported(e.Version))
                 ?? entries.FirstOrDefault(e => IsSupported(e.Version))
                 ?? throw new Exception(
                     $"Для Minecraft {gameVersion} нет Fabric Loader {MinimumVersion} или новее.");
        }
        else
        {
            entry = entries.FirstOrDefault(e => e.Version.Equals(target, StringComparison.OrdinalIgnoreCase))
                ?? throw new Exception(
                    $"Fabric Loader {target} недоступен для Minecraft {gameVersion}. " +
                    "Выберите версию из списка в настройках лаунчера.");
            if (!IsSupported(entry.Version))
                throw new Exception(
                    $"Fabric Loader {entry.Version} несовместим с FluxVisuals 1.1.6: требуется {MinimumVersion} или новее.");
        }

        var libs = new List<FabricLoaderLibrary>
        {
            new($"net.fabricmc:fabric-loader:{entry.Version}", MavenUrl),
        };
        var seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
        {
            VersionResolver.MavenToPath(libs[0].Name),
        };
        foreach (var lib in entry.Libraries)
        {
            if (seen.Add(VersionResolver.MavenToPath(lib.Name))) libs.Add(lib);
        }

        return new FabricLoaderResolution(
            entry.Version,
            string.IsNullOrWhiteSpace(entry.IntermediaryVersion) ? gameVersion : entry.IntermediaryVersion,
            libs);
    }

    /// <summary>Только для офлайн-запуска с проверенной версией по умолчанию.</summary>
    private static FabricLoaderResolution Fallback()
    {
        string[] names =
        {
            "org.ow2.asm:asm:9.10.1",
            "org.ow2.asm:asm-analysis:9.10.1",
            "org.ow2.asm:asm-commons:9.10.1",
            "org.ow2.asm:asm-tree:9.10.1",
            "org.ow2.asm:asm-util:9.10.1",
            "net.fabricmc:sponge-mixin:0.17.3+mixin.0.8.7",
        };
        var libs = new List<FabricLoaderLibrary>
        {
            new($"net.fabricmc:fabric-loader:{FallbackVersion}", MavenUrl),
        };
        libs.AddRange(names.Select(n => new FabricLoaderLibrary(n, MavenUrl)));
        return new FabricLoaderResolution(FallbackVersion, "", libs);
    }

    private static async Task<List<LoaderEntry>> LoadEntriesAsync(string gameVersion, CancellationToken ct)
    {
        string url = $"{MetaBase}/{Uri.EscapeDataString(gameVersion)}";
        string? json;
        try
        {
            json = await Downloader.GetStringAsync(url, ct: ct);
        }
        catch
        {
            return new List<LoaderEntry>();
        }
        if (string.IsNullOrWhiteSpace(json)) return new List<LoaderEntry>();

        var result = new List<LoaderEntry>();
        var seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        using var doc = JsonDocument.Parse(json);
        if (doc.RootElement.ValueKind != JsonValueKind.Array) return result;

        foreach (var el in doc.RootElement.EnumerateArray())
        {
            if (!el.TryGetProperty("loader", out var loader)) continue;
            string? version = GetString(loader, "version");
            if (string.IsNullOrWhiteSpace(version) || !seen.Add(version)) continue;

            var entry = new LoaderEntry
            {
                Version = version,
                Stable = loader.TryGetProperty("stable", out var stable) && stable.ValueKind == JsonValueKind.True,
            };

            if (el.TryGetProperty("intermediary", out var intermediary))
                entry.IntermediaryVersion = GetString(intermediary, "version") ?? gameVersion;

            if (el.TryGetProperty("launcherMeta", out var meta)
                && meta.TryGetProperty("libraries", out var libraries))
            {
                foreach (string group in new[] { "common", "client" })
                {
                    if (!libraries.TryGetProperty(group, out var arr) || arr.ValueKind != JsonValueKind.Array) continue;
                    foreach (var lib in arr.EnumerateArray())
                    {
                        string? name = GetString(lib, "name");
                        if (string.IsNullOrWhiteSpace(name)) continue;
                        string libUrl = GetString(lib, "url") ?? MavenUrl;
                        if (!libUrl.EndsWith('/')) libUrl += "/";
                        entry.Libraries.Add(new FabricLoaderLibrary(name, libUrl));
                    }
                }
            }
            result.Add(entry);
        }
        return result;
    }

    private static string? GetString(JsonElement obj, string name)
        => obj.TryGetProperty(name, out var value) && value.ValueKind == JsonValueKind.String
            ? value.GetString()
            : null;

    public static bool IsSupported(string? version)
        => TryParse(version, out var parsed) && parsed >= MinimumParsed;

    private static bool TryParse(string? text, out Version version)
    {
        version = new Version(0, 0);
        if (string.IsNullOrWhiteSpace(text)) return false;
        string core = text.Split('+', '-')[0].Trim();
        if (!Version.TryParse(core, out var parsed)) return false;
        version = parsed;
        return true;
    }
}
