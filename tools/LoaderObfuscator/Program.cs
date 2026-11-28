using dnlib.DotNet;
using dnlib.DotNet.Emit;

namespace LoaderObfuscator;

internal static class Program
{
    private const char XorKey = (char)0x5A;

    private sealed class Options
    {
        public string Input { get; set; } = string.Empty;
        public string Output { get; set; } = string.Empty;
        public string ExcludeFile { get; set; } = string.Empty;
    }

    private static int Main(string[] args)
    {
        try
        {
            var options = Parse(args);
            if (string.IsNullOrWhiteSpace(options.Input) || string.IsNullOrWhiteSpace(options.Output))
            {
                Console.Error.WriteLine("Usage: LoaderObfuscator --input <dll> --output <dll> [--exclude <file>]");
                return 2;
            }

            var excludes = LoadExclusions(options.ExcludeFile);
            using var module = ModuleDefMD.Load(options.Input);

            var decoderType = module.Find("FluxVisualsLoader.Core.StringObfuscator", false)
                ?? throw new InvalidOperationException("StringObfuscator helper not found in target assembly.");
            var decoder = decoderType.Methods.FirstOrDefault(m => m.Name == "Decode" && m.IsStatic)
                ?? throw new InvalidOperationException("StringObfuscator.Decode not found in target assembly.");

            var literals = CollectStringLiterals(module);
            var renamedMethods = Rename(module, decoder, literals, excludes);
            EncryptStrings(module, decoder);
            InjectAntiDebug(module);
            InjectOpaqueBranches(module, renamedMethods);

            var outputDir = Path.GetDirectoryName(Path.GetFullPath(options.Output));
            if (!string.IsNullOrEmpty(outputDir))
                Directory.CreateDirectory(outputDir);

            module.Write(options.Output);
            Console.WriteLine($"Obfuscated: {options.Input} -> {options.Output}");
            return 0;
        }
        catch (Exception ex)
        {
            Console.Error.WriteLine("Obfuscation failed: " + ex);
            return 1;
        }
    }

    private static Options Parse(string[] args)
    {
        var result = new Options();
        for (var i = 0; i < args.Length; i++)
        {
            switch (args[i])
            {
                case "--input" when i + 1 < args.Length:
                    result.Input = args[++i];
                    break;
                case "--output" when i + 1 < args.Length:
                    result.Output = args[++i];
                    break;
                case "--exclude" when i + 1 < args.Length:
                    result.ExcludeFile = args[++i];
                    break;
                default:
                    throw new ArgumentException($"Unknown argument: {args[i]}");
            }
        }
        return result;
    }

    private static HashSet<string> LoadExclusions(string path)
    {
        var result = new HashSet<string>(StringComparer.Ordinal);
        if (string.IsNullOrWhiteSpace(path) || !File.Exists(path))
            return result;

        foreach (var raw in File.ReadAllLines(path))
        {
            var line = raw.Trim();
            if (line.Length == 0 || line.StartsWith('#'))
                continue;
            result.Add(line);
        }
        return result;
    }

    private static HashSet<string> CollectStringLiterals(ModuleDef module)
    {
        var result = new HashSet<string>(StringComparer.Ordinal);
        foreach (var type in module.GetTypes())
        {
            foreach (var method in type.Methods)
            {
                if (!method.HasBody)
                    continue;
                foreach (var instruction in method.Body.Instructions)
                {
                    if (instruction.OpCode == OpCodes.Ldstr && instruction.Operand is string value)
                        result.Add(value);
                }
            }
        }
        return result;
    }

    private static bool HasAttribute(IHasCustomAttribute provider, string fullName)
    {
        return provider.CustomAttributes.Any(a => a.AttributeType.FullName == fullName);
    }

    private static bool ShouldSkipType(TypeDef type, HashSet<string> excludes, HashSet<string> literals)
    {
        if (type.Name == "<Module>")
            return true;
        if (type.IsEnum || type.IsInterface)
            return true;
        // KeepPublicApi: публичные типы — внешний контракт и XAML-точки входа.
        if (type.IsPublic || type.IsNestedPublic)
            return true;
        if (type.Name.String.StartsWith("<", StringComparison.Ordinal))
            return true;
        if (type.FullName.Contains("AnonymousType") || type.FullName.Contains("DisplayClass"))
            return true;
        if (HasAttribute(type, "System.Runtime.CompilerServices.CompilerGeneratedAttribute"))
            return true;
        if (HasAttribute(type, "System.SerializableAttribute"))
            return true;

        var baseName = type.BaseType?.FullName ?? string.Empty;
        if (baseName is "System.Windows.Window"
            or "System.Windows.Application"
            or "System.Windows.Controls.UserControl"
            or "System.Windows.Controls.Page")
            return true;
        if (baseName.StartsWith("System.Windows.", StringComparison.Ordinal))
            return true;

        if (excludes.Contains(type.FullName) || excludes.Contains(type.Name.String))
            return true;
        if (literals.Contains(type.FullName) || literals.Contains(type.Name.String))
            return true;

        return false;
    }

    private static bool CanRenameField(FieldDef field, HashSet<string> excludes, HashSet<string> literals)
    {
        if (field.IsLiteral || field.IsSpecialName || field.IsPublic)
            return false;
        if (literals.Contains(field.Name.String))
            return false;
        if (excludes.Contains(field.Name.String))
            return false;
        if (HasAttribute(field, "System.Text.Json.Serialization.JsonPropertyNameAttribute"))
            return false;
        return true;
    }

    private static bool CanRenameMethod(MethodDef method, MethodDef decoder, ModuleDef module,
        HashSet<string> excludes, HashSet<string> literals)
    {
        if (module.EntryPoint == method)
            return false;
        // KeepPublicApi: публичные методы — внешний контракт.
        // Декодер строк — исключение: он внутренний по смыслу, но объявлен public.
        if (method.IsPublic && method != decoder)
            return false;
        if (method.IsSpecialName || method.IsVirtual || method.IsAbstract || method.IsNewSlot || method.IsFinal)
            return false;
        if ((method.Attributes & MethodAttributes.PinvokeImpl) != 0
            || method.IsRuntime || method.IsInternalCall || method.IsUnmanaged)
            return false;
        var name = method.Name.String;
        if (name is ".ctor" or ".cctor")
            return false;
        if (name.StartsWith("get_", StringComparison.Ordinal)
            || name.StartsWith("set_", StringComparison.Ordinal)
            || name.StartsWith("add_", StringComparison.Ordinal)
            || name.StartsWith("remove_", StringComparison.Ordinal)
            || name.StartsWith("op_", StringComparison.Ordinal))
            return false;
        if (literals.Contains(name))
            return false;
        if (excludes.Contains(name))
            return false;
        if (HasAttribute(method, "System.Runtime.CompilerServices.CompilerGeneratedAttribute"))
            return false;
        if (HasAttribute(method, "System.Text.Json.Serialization.JsonConstructorAttribute"))
            return false;

        return true;
    }

    private static List<MethodDef> Rename(ModuleDef module, MethodDef decoder,
        HashSet<string> literals, HashSet<string> excludes)
    {
        var renamedMethods = new List<MethodDef>();
        var usedTypeNames = new HashSet<string>(module.GetTypes().Select(t => t.Name.String), StringComparer.Ordinal);
        var typeNames = new NameGenerator(usedTypeNames);

        foreach (var type in module.GetTypes().ToList())
        {
            if (ShouldSkipType(type, excludes, literals))
                continue;

            type.Name = typeNames.Next();

            var usedMemberNames = new HashSet<string>(
                type.Methods.Select(m => m.Name.String)
                    .Concat(type.Fields.Select(f => f.Name.String)),
                StringComparer.Ordinal);
            var memberNames = new NameGenerator(usedMemberNames);

            foreach (var field in type.Fields.ToList())
            {
                if (CanRenameField(field, excludes, literals))
                    field.Name = memberNames.Next();
            }

            foreach (var method in type.Methods.ToList())
            {
                if (CanRenameMethod(method, decoder, module, excludes, literals))
                {
                    method.Name = memberNames.Next();
                    renamedMethods.Add(method);
                }
            }
        }
        return renamedMethods;
    }

    private static void InjectAntiDebug(ModuleDef module)
    {
        var entry = module.EntryPoint;
        if (entry?.HasBody != true)
            return;

        var isAttached = module.Import(
            typeof(System.Diagnostics.Debugger).GetProperty("IsAttached")!.GetMethod!);
        var exit = module.Import(
            typeof(Environment).GetMethod("Exit", new[] { typeof(int) })!);

        var instructions = entry.Body.Instructions;
        var original = instructions[0];
        var prefix = new[]
        {
            Instruction.Create(OpCodes.Call, isAttached),
            Instruction.Create(OpCodes.Brfalse, original),
            Instruction.Create(OpCodes.Ldc_I4_1),
            Instruction.Create(OpCodes.Call, exit)
        };
        for (var i = 0; i < prefix.Length; i++)
            instructions.Insert(i, prefix[i]);

        entry.Body.MaxStack = (ushort)Math.Max((int)entry.Body.MaxStack, 1);
        entry.Body.SimplifyBranches();
        entry.Body.OptimizeBranches();
    }

    private static void InjectOpaqueBranches(ModuleDef module, IEnumerable<MethodDef> methods)
    {
        var tickCount = module.Import(
            typeof(Environment).GetProperty("TickCount")!.GetMethod!);

        foreach (var method in methods)
        {
            if (!method.HasBody || method.Body.ExceptionHandlers.Count > 0)
                continue;

            var instructions = method.Body.Instructions;
            if (instructions.Count < 8 || instructions.Count > 400)
                continue;

            var original = instructions[0];
            var prefix = new[]
            {
                Instruction.Create(OpCodes.Call, tickCount),
                Instruction.Create(OpCodes.Ldc_I4_0),
                Instruction.Create(OpCodes.And),
                Instruction.Create(OpCodes.Brtrue, original),
                Instruction.Create(OpCodes.Ldc_I4_0),
                Instruction.Create(OpCodes.Pop),
                Instruction.Create(OpCodes.Ldc_I4_0),
                Instruction.Create(OpCodes.Pop),
                Instruction.Create(OpCodes.Br, original)
            };
            for (var i = 0; i < prefix.Length; i++)
                instructions.Insert(i, prefix[i]);

            method.Body.MaxStack = (ushort)Math.Max((int)method.Body.MaxStack, 2);
            method.Body.SimplifyBranches();
            method.Body.OptimizeBranches();
        }
    }

    private static void EncryptStrings(ModuleDef module, MethodDef decoder)
    {
        foreach (var type in module.GetTypes())
        {
            foreach (var method in type.Methods)
            {
                if (method == decoder || !method.HasBody)
                    continue;

                var instructions = method.Body.Instructions;
                var modified = false;
                var positions = new List<int>();
                for (var i = 0; i < instructions.Count; i++)
                {
                    if (instructions[i].OpCode == OpCodes.Ldstr && instructions[i].Operand is string value)
                        positions.Add(i);
                }

                for (var i = positions.Count - 1; i >= 0; i--)
                {
                    var index = positions[i];
                    var original = (string)instructions[index].Operand!;
                    instructions[index].Operand = Encrypt(original);
                    instructions.Insert(index + 1, Instruction.Create(OpCodes.Call, decoder));
                    modified = true;
                }

                if (modified)
                {
                    method.Body.SimplifyBranches();
                    method.Body.OptimizeBranches();
                }
            }
        }
    }

    private static string Encrypt(string value)
    {
        var chars = value.ToCharArray();
        for (var i = 0; i < chars.Length; i++)
            chars[i] = (char)(chars[i] ^ XorKey);
        return new string(chars);
    }

    private sealed class NameGenerator
    {
        private readonly HashSet<string> _used;
        private int _index;

        public NameGenerator(HashSet<string> used)
        {
            _used = new HashSet<string>(used, StringComparer.Ordinal);
        }

        public string Next()
        {
            while (true)
            {
                var name = Encode(_index++);
                if (_used.Add(name))
                    return name;
            }
        }

        private static string Encode(int value)
        {
            var chars = new List<char>();
            do
            {
                var slot = value % 52;
                chars.Add(slot < 26 ? (char)('a' + slot) : (char)('A' + slot - 26));
                value /= 52;
            } while (value > 0);
            return new string(chars.ToArray());
        }
    }
}
