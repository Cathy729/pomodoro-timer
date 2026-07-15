using System;
using System.ComponentModel;
using System.Runtime.CompilerServices;

namespace PomodoroTimer.Models;

/// <summary>
/// 计时器类型
/// </summary>
public enum TimerType
{
    Work,
    Break
}

/// <summary>
/// 番茄钟预设项 — 一组中的单个时间段
/// </summary>
public class TimerPreset : INotifyPropertyChanged
{
    private string _name = "";
    private TimeSpan _duration = TimeSpan.FromMinutes(25);
    private TimerType _type = TimerType.Work;
    private int _index;

    /// <summary>在列表中的序号（1-based）</summary>
    public int Index
    {
        get => _index;
        set { _index = value; OnPropertyChanged(); }
    }

    public string Name
    {
        get => _name;
        set { _name = value; OnPropertyChanged(); }
    }

    public TimeSpan Duration
    {
        get => _duration;
        set { _duration = value; OnPropertyChanged(); OnPropertyChanged(nameof(DurationText)); }
    }

    public TimerType Type
    {
        get => _type;
        set { _type = value; OnPropertyChanged(); OnPropertyChanged(nameof(TypeText)); OnPropertyChanged(nameof(TypeColor)); }
    }

    /// <summary>显示用的时长文本 (MM:SS)</summary>
    public string DurationText =>
        $"{(int)Duration.TotalMinutes:D2}:{Duration.Seconds:D2}";

    /// <summary>类型文本</summary>
    public string TypeText => Type == TimerType.Work ? "🍅 工作" : "☕ 休息";

    /// <summary>类型对应的颜色</summary>
    public string TypeColor => Type == TimerType.Work ? "#E74C3C" : "#3498DB";

    private bool _isCurrent;
    /// <summary>是否为当前正在执行的预设</summary>
    public bool IsCurrent
    {
        get => _isCurrent;
        set { _isCurrent = value; OnPropertyChanged(); }
    }

    public event PropertyChangedEventHandler? PropertyChanged;

    private void OnPropertyChanged([CallerMemberName] string? name = null) =>
        PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(name));

    /// <summary>创建默认预设的快捷方法</summary>
    public static TimerPreset CreateDefault()
    {
        var presets = new[]
        {
            new TimerPreset { Name = "番茄 1", Duration = TimeSpan.FromMinutes(25), Type = TimerType.Work },
            new TimerPreset { Name = "短休息", Duration = TimeSpan.FromMinutes(5),  Type = TimerType.Break },
            new TimerPreset { Name = "番茄 2", Duration = TimeSpan.FromMinutes(25), Type = TimerType.Work },
            new TimerPreset { Name = "长休息", Duration = TimeSpan.FromMinutes(15), Type = TimerType.Break },
        };
        // 返回第一个，调用方应批量添加
        return presets[0];
    }

    public static TimerPreset[] CreateDefaults() => new[]
    {
        new TimerPreset { Name = "番茄 1", Duration = TimeSpan.FromMinutes(25), Type = TimerType.Work },
        new TimerPreset { Name = "短休息", Duration = TimeSpan.FromMinutes(5),  Type = TimerType.Break },
        new TimerPreset { Name = "番茄 2", Duration = TimeSpan.FromMinutes(25), Type = TimerType.Work },
        new TimerPreset { Name = "长休息", Duration = TimeSpan.FromMinutes(15), Type = TimerType.Break },
    };

    public TimerPreset Clone() => new()
    {
        Name = this.Name,
        Duration = this.Duration,
        Type = this.Type
    };
}
