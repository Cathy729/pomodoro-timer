using System.IO;
using System.Text.Json;
using PomodoroTimer.Models;

namespace PomodoroTimer.Services;

/// <summary>
/// 番茄钟预设持久化服务 — JSON 文件存储
/// </summary>
public static class PresetStorageService
{
    private const int MaxSavedCount = 10;

    private static string StorageDir =>
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "番茄钟");

    private static string StorageFile =>
        Path.Combine(StorageDir, "presets.json");

    private static readonly JsonSerializerOptions JsonOptions = new()
    {
        WriteIndented = true,
        Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping
    };

    /// <summary>读取所有已保存配置</summary>
    public static List<SavedPresetCollection> LoadAll()
    {
        if (!File.Exists(StorageFile)) return new();
        try
        {
            var json = File.ReadAllText(StorageFile);
            var root = JsonSerializer.Deserialize<PresetStorageRoot>(json, JsonOptions);
            return root?.Saved ?? new();
        }
        catch { return new(); }
    }

    /// <summary>保存配置（最多 10 个）</summary>
    public static bool Save(string name, List<TimerPreset> presets)
    {
        var all = LoadAll();
        // 同名覆盖
        var existing = all.FirstOrDefault(s => s.Name == name);
        if (existing != null)
            all.Remove(existing);
        else if (all.Count >= MaxSavedCount)
            return false; // 超出上限

        all.Insert(0, new SavedPresetCollection
        {
            Name = name,
            SavedAt = DateTime.Now,
            Presets = presets.Select(PresetDto.FromPreset).ToList()
        });

        Directory.CreateDirectory(StorageDir);
        var root = new PresetStorageRoot { Saved = all };
        var json = JsonSerializer.Serialize(root, JsonOptions);
        File.WriteAllText(StorageFile, json);
        return true;
    }

    /// <summary>删除指定配置</summary>
    public static void Delete(string name)
    {
        var all = LoadAll();
        all.RemoveAll(s => s.Name == name);
        Directory.CreateDirectory(StorageDir);
        var root = new PresetStorageRoot { Saved = all };
        File.WriteAllText(StorageFile, JsonSerializer.Serialize(root, JsonOptions));
    }

    /// <summary>当前已保存数量</summary>
    public static int Count => LoadAll().Count;
}
