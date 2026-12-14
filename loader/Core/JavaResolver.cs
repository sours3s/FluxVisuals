using System.Diagnostics;
using System.Formats.Tar;
using System.IO.Compression;
using System.Runtime.InteropServices;

namespace FluxVisualsLoader.Core;

/// <summary>Поиск или скачивание Java 21 для запуска игры.</summary>
public static class JavaResolver
{
    private static readonly string[] LinuxCandidates =
    {
        "/usr/lib/jvm/java-21-openjdk/bin/java",
        "/usr/lib/jvm/java-21-openjdk-amd64/bin/java",
        "/usr/lib/jvm/java-21-temurin/bin/java",
        "/usr/java/jdk-21/bin/java",
        "/opt/java/openjdk/bin/java"
    };

    public static string? FindJava(string? configured)
    {
        if (!string.IsNullOrWhiteSpace(configured) && File.Exists(configured))
            return configured;

        string binaryName = RuntimeInformation.IsOSPlatform(OSPlatform.Windows) ? "java.exe" : "java";

        string? javaHome = Environment.GetEnvironmentVariable("JAVA_HOME");
        if (!string.IsNullOrWhiteSpace(javaHome))
        {
            string j = Path.Combine(javaHome, "bin", binaryName);
            if (File.Exists(j)) return j;
        }

        if (RuntimeInformation.IsOSPlatform(OSPlatform.Windows))
        {
            foreach (string pattern in GetWindowsCandidates())
            {
                if (!pattern.Contains('*'))
                {
                    if (File.Exists(pattern)) return pattern;
                }
                else
                {
                    string dir = Path.GetDirectoryName(pattern)!;
                    if (Directory.Exists(dir))
                    {
                        var match = Directory.EnumerateFiles(dir, Path.GetFileName(pattern)).FirstOrDefault();
                        if (match != null) return match;
                    }
                }
            }
        }
        else
        {
            foreach (string candidate in LinuxCandidates)
                if (File.Exists(candidate)) return candidate;
        }

        foreach (string dir in (Environment.GetEnvironmentVariable("PATH") ?? "").Split(Path.PathSeparator))
        {
            if (string.IsNullOrWhiteSpace(dir)) continue;
            string candidate = Path.Combine(dir, binaryName);
            if (File.Exists(candidate)) return candidate;
        }

        return null;
    }

    /// <summary>Скачивает JDK21 (Adoptium) в gameDir/java/java21 для текущей ОС.</summary>
    public static async Task<string> DownloadJavaAsync(string gameDir, CancellationToken ct)
    {
        string javaDir = Path.Combine(gameDir, "java", "java21");
        string binaryName = RuntimeInformation.IsOSPlatform(OSPlatform.Windows) ? "java.exe" : "java";
        string javaExe = Path.Combine(javaDir, "bin", binaryName);
        if (File.Exists(javaExe)) return javaExe;

        Directory.CreateDirectory(Path.GetDirectoryName(javaDir)!);
        bool windows = RuntimeInformation.IsOSPlatform(OSPlatform.Windows);
        bool mac = RuntimeInformation.IsOSPlatform(OSPlatform.OSX);
        string os = windows ? "windows" : mac ? "mac" : "linux";
        string arch = RuntimeInformation.ProcessArchitecture == Architecture.Arm64 ? "aarch64" : "x64";

        string archivePath = Path.Combine(Path.GetTempPath(), windows
            ? "fluxvisuals-jdk21.zip"
            : "fluxvisuals-jdk21.tar.gz");
        string url = $"https://api.adoptium.net/v3/binary/latest/21/ga/{os}/{arch}/jdk/hotspot/normal/eclipse";

        await Downloader.DownloadAsync(url, archivePath, null, ct);
        if (Directory.Exists(javaDir))
        {
            try { Directory.Delete(javaDir, true); } catch { }
        }
        string extractDir = Path.Combine(Path.GetDirectoryName(javaDir)!, "_extract");
        if (Directory.Exists(extractDir)) { try { Directory.Delete(extractDir, true); } catch { } }
        Directory.CreateDirectory(extractDir);

        if (windows)
            ZipFile.ExtractToDirectory(archivePath, extractDir);
        else
            ExtractTarGz(archivePath, extractDir);

        string inner = Directory.EnumerateDirectories(extractDir).FirstOrDefault() ?? extractDir;
        Directory.CreateDirectory(javaDir);
        CopyDir(inner, javaDir);
        try { Directory.Delete(extractDir, true); } catch { }

        if (!RuntimeInformation.IsOSPlatform(OSPlatform.Windows) && File.Exists(javaExe))
            Process.Start("chmod", $"+x \"{javaExe}\"")?.WaitForExit();
        return javaExe;
    }

    public static bool IsJavaUsable(string javaExe)
    {
        try
        {
            var psi = new ProcessStartInfo(javaExe, "-version") { UseShellExecute = false, RedirectStandardError = true, RedirectStandardOutput = true };
            using var p = Process.Start(psi);
            if (p == null) return false;
            string outText = p.StandardError.ReadToEnd() + p.StandardOutput.ReadToEnd();
            p.WaitForExit(8000);
            return outText.Contains("version \"21");
        }
        catch { return false; }
    }

    private static IEnumerable<string> GetWindowsCandidates()
    {
        yield return @"C:\Program Files\Java\jdk-21\bin\java.exe";
        yield return @"C:\Program Files\Java\jdk-22\bin\java.exe";
        yield return @"C:\Program Files\Java\jdk-23\bin\java.exe";
        yield return @"C:\Program Files\Eclipse Adoptium\jdk-21*\bin\java.exe";
        yield return @"C:\Program Files\Microsoft\jdk-21*\bin\java.exe";
        yield return @"C:\Program Files\Zulu\zulu-21*\bin\java.exe";
    }

    private static void ExtractTarGz(string archivePath, string destination)
    {
        using var gzip = File.OpenRead(archivePath);
        using var tar = new GZipStream(gzip, CompressionMode.Decompress);
        TarFile.ExtractToDirectory(tar, destination, overwriteFiles: true);
    }

    private static void CopyDir(string src, string dst)
    {
        foreach (string dir in Directory.EnumerateDirectories(src, "*", SearchOption.AllDirectories))
        {
            string relative = Path.GetRelativePath(src, dir);
            Directory.CreateDirectory(Path.Combine(dst, relative));
        }
        foreach (string file in Directory.EnumerateFiles(src, "*", SearchOption.AllDirectories))
        {
            string relative = Path.GetRelativePath(src, file);
            string target = Path.Combine(dst, relative);
            Directory.CreateDirectory(Path.GetDirectoryName(target)!);
            File.Copy(file, target, true);
        }
    }
}
