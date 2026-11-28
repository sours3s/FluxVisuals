using System.Text.Json.Serialization;
using System.Text.RegularExpressions;

namespace FluxVisualsLoader.Core;

/// <summary>Требование к версии Fabric Loader из fabric.mod.json установленного мода.</summary>
public sealed class FabricLoaderRequirement
{
    [JsonPropertyName("mod")] public string Mod { get; set; } = "";
    [JsonPropertyName("version")] public string Version { get; set; } = "";
}

/// <summary>Конфликт выбранной версии загрузчика с требованием конкретного мода.</summary>
public sealed class FabricLoaderConflict
{
    [JsonPropertyName("mod")] public string Mod { get; set; } = "";
    [JsonPropertyName("required")] public string Required { get; set; } = "";
    [JsonPropertyName("selected")] public string Selected { get; set; } = "";
}

/// <summary>
/// Предпроверка depends.fabricloader у установленных модов. Загружается локально,
/// без сети: лаунчер должен предупредить о несовместимости до запуска игры.
/// </summary>
public static class FabricDependencyService
{
    /// <summary>Собирает требования из архивов в папке mods игровой директории.</summary>
    public static List<FabricLoaderRequirement> Collect(string gameDir)
    {
        var result = new List<FabricLoaderRequirement>();
        if (string.IsNullOrWhiteSpace(gameDir)) return result;

        string modsDir = Path.Combine(gameDir, "mods");
        if (!Directory.Exists(modsDir)) return result;

        foreach (string file in Directory.EnumerateFiles(modsDir))
        {
            string ext = Path.GetExtension(file).ToLowerInvariant();
            if (ext is not (".jar" or ".zip")) continue;
            string? version = ModMetaService.ReadFabricLoaderDependency(file);
            if (string.IsNullOrWhiteSpace(version)) continue;
            result.Add(new FabricLoaderRequirement
            {
                Mod = Path.GetFileName(file),
                Version = version.Trim(),
            });
        }
        return result;
    }

    /// <summary>
    /// Возвращает только реальные конфликты. Для "auto" проверка не выполняется:
    /// конкретная версия будет выбрана FabricLoaderService.ResolveAsync при запуске.
    /// </summary>
    public static List<FabricLoaderConflict> Check(
        IEnumerable<FabricLoaderRequirement> requirements, string? selected)
    {
        var result = new List<FabricLoaderConflict>();
        string? target = selected?.Trim();
        if (string.IsNullOrWhiteSpace(target)
            || target.Equals(FabricLoaderService.AutoValue, StringComparison.OrdinalIgnoreCase))
            return result;

        foreach (var req in requirements)
        {
            if (string.IsNullOrWhiteSpace(req.Version)) continue;
            if (!Satisfies(req.Version, target))
            {
                result.Add(new FabricLoaderConflict
                {
                    Mod = req.Mod,
                    Required = req.Version,
                    Selected = target,
                });
            }
        }
        return result;
    }

    /// <summary>
    /// Поддерживает одиночное ограничение и несколько условий через запятую/пробел:
    /// "&gt;=0.17.3", "&gt;=0.15 &lt;0.20", "*". Неизвестный синтаксис не блокирует запуск:
    /// лучше доверить проверку самому Fabric, чем ошибочно запретить рабочую версию.
    /// </summary>
    private static bool Satisfies(string requirement, string version)
    {
        if (!TryParseVersion(version, out var actual)) return true;

        string[] clauses = Regex.Split(requirement, @"[\s,]+")
            .Select(c => c.Trim())
            .Where(c => c.Length > 0)
            .ToArray();
        if (clauses.Length == 0) return true;

        foreach (string clause in clauses)
        {
            if (clause == "*" || clause.Equals("any", StringComparison.OrdinalIgnoreCase)) continue;

            Match m = Regex.Match(clause, @"^(>=|<=|!=|>|<|=|\^|~)?\s*(.+)$");
            if (!m.Success) continue;
            string op = m.Groups[1].Value;
            string raw = m.Groups[2].Value.Trim();
            if (!TryParseVersion(raw, out var expected)) continue;

            bool ok = op switch
            {
                ">=" => actual >= expected,
                ">" => actual > expected,
                "<=" => actual <= expected,
                "<" => actual < expected,
                "!=" => actual != expected,
                "=" or "" => actual == expected,
                "^" => actual >= expected && actual.Major == expected.Major,
                "~" => actual >= expected && actual.Major == expected.Major && actual.Minor == expected.Minor,
                _ => true,
            };
            if (!ok) return false;
        }
        return true;
    }

    private static bool TryParseVersion(string text, out Version version)
    {
        version = new Version(0, 0);
        string core = text.Split('+', '-')[0].Trim();
        if (!Version.TryParse(core, out var parsed)) return false;
        version = parsed;
        return true;
    }
}
