namespace PomodoroTimer.Models;

/// <summary>
/// 提示音文件元数据
/// </summary>
public class SoundFile
{
    /// <summary>显示名称</summary>
    public string Name { get; set; } = "";

    /// <summary>文件名（含扩展名）</summary>
    public string FileName { get; set; } = "";

    /// <summary>时长（秒）</summary>
    public double DurationSeconds { get; set; }

    /// <summary>时长显示文本 (M:SS 或 0:SS)</summary>
    public string DurationText
    {
        get
        {
            int total = (int)DurationSeconds;
            int m = total / 60, s = total % 60;
            return $"{m}:{s:D2}";
        }
    }

    /// <summary>分类：提示音 / 音乐</summary>
    public string Category { get; set; } = "";

    public override string ToString() => $"{Name} [{DurationText}]";
}
