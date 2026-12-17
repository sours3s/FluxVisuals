using System.Diagnostics;
using System.Net.Http;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Text.Json;
using System.Text.RegularExpressions;

namespace FluxVisualsLoader.Core;

/// <summary>Автообновление лоадера: проверка GitHub Releases, скачивание и замена exe.</summary>
public static class UpdateService
{
    public static Version CurrentVersion =>
        Assembly.GetExecutingAssembly().GetName().Version ?? new Version(0, 0, 0);

    /// <summary>Временная папка обновления. Не лежит рядом с exe — рабочий стол остаётся чистым.</summary>
    public static string UpdateDir
    {
        get
        {
            string dir = Path.Combine(Path.GetTempPath(), "FluxVisuals", "update");
            Directory.CreateDirectory(dir);
            return dir;
        }
    }

    /// <summary>Версия и ссылка на лоадер берутся из админ-панели (/api/mod/version).
    /// Возвращает null, если обновлений нет или сервер недоступен.</summary>
    public static async Task<UpdateInfo?> CheckAsync(string authServerUrl, CancellationToken ct = default)
    {
        try
        {
            var info = await AuthService.GetModVersionAsync(authServerUrl);
            bool unix = !OperatingSystem.IsWindows();
            string url = unix ? info?.LoaderLinuxDownloadUrl ?? "" : info?.LoaderDownloadUrl ?? "";
            string versionText = unix ? info?.LoaderLinuxVersion ?? "" : info?.LoaderVersion ?? "";

            // На Unix не подменяем запуск Windows-exe: если Linux-ассет не настроен, обновления нет.
            if (info == null || string.IsNullOrWhiteSpace(url) ||
                string.IsNullOrWhiteSpace(versionText) ||
                !Version.TryParse(versionText, out var version))
            {
                return null;
            }

            if (version <= CurrentVersion) return null;
            return new UpdateInfo(version, versionText, url);
        }
        catch (Exception ex)
        {
            LauncherLog.Warn($"Update check failed: {ex.Message}");
            return null;
        }
    }

    public static Task DownloadAsync(string url, string dest, Action<long, long?>? progress = null, CancellationToken ct = default)
        => Downloader.DownloadAsync(url, dest, progress, ct);

    /// <summary>Скачивает новый exe во временную папку и запускает скрытый updater.bat оттуда же:
    /// ждёт выхода текущего процесса, заменяет exe и перезапускает его. config.json не трогаем.</summary>
    public static void ApplyAndRestart(string currentExePath, string newExePath)
    {
        if (RuntimeInformation.IsOSPlatform(OSPlatform.Linux) || RuntimeInformation.IsOSPlatform(OSPlatform.OSX))
        {
            ApplyUnixUpdate(currentExePath, newExePath);
            return;
        }

        string dir = UpdateDir;
        string exeName = Path.GetFileName(currentExePath);
        string batPath = Path.Combine(dir, "updater.bat");

        string bat =
            "@echo off\r\n" +
            "title FluxVisuals Updater\r\n" +
            "timeout /t 2 /nobreak >nul\r\n" +
            "set \"DST=" + currentExePath + "\"\r\n" +
            "set \"NEW=" + newExePath + "\"\r\n" +
            "set /a n=0\r\n" +
            ":retry\r\n" +
            "move /Y \"%NEW%\" \"%DST%\" >nul 2>&1\r\n" +
            "if not errorlevel 1 goto done\r\n" +
            "taskkill /F /IM " + exeName + " >nul 2>&1\r\n" +
            "timeout /t 1 /nobreak >nul\r\n" +
            "set /a n+=1\r\n" +
            "if %n% lss 30 goto retry\r\n" +
            ":done\r\n" +
            "start \"\" \"%DST%\"\r\n" +
            "del \"%~f0\"\r\n";

        try { File.WriteAllText(batPath, bat); }
        catch (Exception ex)
        {
            LauncherLog.Error($"Failed to write updater.bat: {ex.Message}");
            return;
        }

        Process.Start(new ProcessStartInfo(batPath)
        {
            UseShellExecute = true,
            WindowStyle = ProcessWindowStyle.Hidden,
            WorkingDirectory = dir
        });
    }

    private static void ApplyUnixUpdate(string currentPath, string newPath)
    {
        string dir = UpdateDir;
        string scriptPath = Path.Combine(dir, "updater-linux.sh");
        string appDir = Path.GetDirectoryName(currentPath) ?? AppContext.BaseDirectory;
        string stage = Path.Combine(dir, "stage");
        string appExe = Path.Combine(appDir, "FluxVisualsLoader.Linux");

        // Новый Linux-ассет — tar.gz с apphost и папкой Web. Старый путь (обычный бинарник)
        // оставляем рабочим для обратной совместимости.
        string shell = newPath.EndsWith(".tar.gz", StringComparison.OrdinalIgnoreCase)
            ? "#!/bin/sh\n" +
              "set -e\n" +
              "sleep 2\n" +
              "APP=" + QuoteShell(appDir) + "\n" +
              "ARCHIVE=" + QuoteShell(newPath) + "\n" +
              "STAGE=" + QuoteShell(stage) + "\n" +
              "EXE=" + QuoteShell(appExe) + "\n" +
              "rm -rf -- \"$STAGE\"\n" +
              "mkdir -p -- \"$STAGE\"\n" +
              "tar -xzf \"$ARCHIVE\" -C \"$STAGE\"\n" +
              "i=0\n" +
              "while [ \"$i\" -lt 30 ]; do\n" +
              "  if mv -f -- \"$STAGE/FluxVisualsLoader.Linux\" \"$EXE\" 2>/dev/null; then\n" +
              "    mkdir -p -- \"$APP/Web\"\n" +
              "    cp -a -- \"$STAGE/Web/.\" \"$APP/Web/\" 2>/dev/null || true\n" +
              "    if [ -f \"$STAGE/FluxVisualsLoader.Linux.pdb\" ]; then mv -f -- \"$STAGE/FluxVisualsLoader.Linux.pdb\" \"$APP/FluxVisualsLoader.Linux.pdb\" 2>/dev/null || true; fi\n" +
              "    chmod +x -- \"$EXE\"\n" +
              "    nohup \"$EXE\" >/dev/null 2>&1 &\n" +
              "    rm -rf -- \"$STAGE\" \"$ARCHIVE\" \"$0\"\n" +
              "    exit 0\n" +
              "  fi\n" +
              "  i=$((i+1))\n" +
              "  sleep 1\n" +
              "done\n" +
              "exit 1\n"
            : "#!/bin/sh\n" +
              "set -e\n" +
              "sleep 2\n" +
              "i=0\n" +
              "while [ \"$i\" -lt 30 ]; do\n" +
              "  if mv -f -- " + QuoteShell(newPath) + " " + QuoteShell(appExe) + " 2>/dev/null; then\n" +
              "    chmod +x -- " + QuoteShell(appExe) + "\n" +
              "    nohup " + QuoteShell(appExe) + " >/dev/null 2>&1 &\n" +
              "    rm -f -- " + QuoteShell(scriptPath) + "\n" +
              "    exit 0\n" +
              "  fi\n" +
              "  i=$((i+1))\n" +
              "  sleep 1\n" +
              "done\n" +
              "exit 1\n";

        File.WriteAllText(scriptPath, shell);
        Process.Start("/bin/chmod", $"+x {QuoteShell(scriptPath)}")?.WaitForExit();
        Process.Start(new ProcessStartInfo("/bin/sh")
        {
            ArgumentList = { scriptPath },
            UseShellExecute = false,
            CreateNoWindow = true,
            WorkingDirectory = dir
        });
    }

    private static string QuoteShell(string value)
        => "\'" + value.Replace("\'", "\'\\\'\'") + "\'";
}

public record UpdateInfo(Version Version, string Tag, string DownloadUrl);
