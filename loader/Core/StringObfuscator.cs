using System.Runtime.CompilerServices;

namespace FluxVisualsLoader.Core;

/// <summary>
/// Рантайм-декодер строковых литералов, зашифрованных LoaderObfuscator.
/// Класс и метод не шифруются, но намеренно получают случайные имена.
/// </summary>
internal static class StringObfuscator
{
    private const char Key = (char)0x5A;

    [MethodImpl(MethodImplOptions.NoInlining)]
    public static string Decode(string value)
    {
        var chars = value.ToCharArray();
        for (var i = 0; i < chars.Length; i++)
            chars[i] = (char)(chars[i] ^ Key);
        return new string(chars);
    }
}
