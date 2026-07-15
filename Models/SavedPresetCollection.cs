using System.Text.Json;

namespace PomodoroTimer.Models;

/// <summary>
/// 用户保存的一组番茄钟预设配置
/// </summary>
public class SavedPresetCollection
{
    /// <summary>用户命名的配置名称</summary>
    public string Name { get; set; } = "";

    /// <summary>保存时间</summary>
    public DateTime SavedAt { get; set; } = DateTime.Now;

    /// <summary>预设列表的 JSON 序列化数据</summary>
    public List<PresetDto> Presets { get; set; } = new();
}

/// <summary>
/// 预设的 DTO（用于 JSON 序列化）
/// </summary>
public class PresetDto
{
    public string Name { get; set; } = "";
    public string Duration { get; set; } = "00:25:00";
    public string Type { get; set; } = "Work";

    public TimerPreset ToPreset() => new()
    {
        Name = Name,
        Duration = TimeSpan.Parse(Duration),
        Type = Enum.Parse<TimerType>(Type)
    };

    public static PresetDto FromPreset(TimerPreset p) => new()
    {
        Name = p.Name,
        Duration = p.Duration.ToString(),
        Type = p.Type.ToString()
    };
}

/// <summary>
/// 所有保存配置的根对象
/// </summary>
public class PresetStorageRoot
{
    public List<SavedPresetCollection> Saved { get; set; } = new();
}
