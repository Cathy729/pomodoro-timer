using System;
using System.Collections.ObjectModel;
using System.Linq;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Threading;
using PomodoroTimer.Models;
using PomodoroTimer.Services;

namespace PomodoroTimer;

/// <summary>
/// 番茄钟主窗口 — 管理预设、计时、迷你窗口和全屏提醒
/// </summary>
public partial class MainWindow : Window
{
    // ==================== 状态字段 ====================
    private readonly ObservableCollection<TimerPreset> _presets = new();
    private readonly DispatcherTimer _timer;
    private DateTime _timerEndTime;
    private TimeSpan _totalDuration;
    private int _currentIndex = -1;
    private bool _isRunning = false;
    private bool _isPaused = false;
    private TimeSpan _pausedRemaining;
    private MiniWindow? _miniWindow;
    private readonly SoundService _soundService = new();

    /// <summary>设为 true 时彻底关闭，不隐藏到托盘</summary>
    public bool ForceClose { get; set; } = false;

    // ==================== 构造 ====================
    public MainWindow()
    {
        InitializeComponent();
        _timer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(200) };
        _timer.Tick += Timer_Tick;

        // 尝试加载上次退出时自动保存的预设
        var autoSaved = PresetStorageService.LoadAll()
            .FirstOrDefault(s => s.Name == "_auto_save");
        if (autoSaved != null)
        {
            foreach (var dto in autoSaved.Presets)
                _presets.Add(dto.ToPreset());
        }
        else
        {
            foreach (var p in TimerPreset.CreateDefaults())
                _presets.Add(p);
        }
        ReindexPresets();
        PresetListControl.ItemsSource = _presets;
        SelectPreset(0);

        // 初始化提示音选择器
        SoundSelector.ItemsSource = _soundService.Sounds;
        if (_soundService.Sounds.Count > 0)
            SoundSelector.SelectedIndex = 0;
    }

    // ==================== 计时器核心 ====================
    private void Timer_Tick(object? sender, EventArgs e)
    {
        if (!_isRunning || _isPaused) return;
        var remaining = _timerEndTime - DateTime.Now;
        if (remaining <= TimeSpan.Zero)
        {
            remaining = TimeSpan.Zero;
            OnTimerFinished();
        }
        UpdateTimerDisplay(remaining);
    }

    private void StartTimer()
    {
        if (_presets.Count == 0) return;
        if (_currentIndex < 0 || _currentIndex >= _presets.Count)
            SelectPreset(0);

        _totalDuration = _presets[_currentIndex].Duration;
        _timerEndTime = DateTime.Now + _totalDuration;
        _isRunning = true;
        _isPaused = false;
        _timer.Start();

        StartBtn.IsEnabled = false;
        PauseBtn.IsEnabled = true;
        MiniBtn.IsEnabled = true;
        UpdateTimerDisplay(_totalDuration);
    }

    private void PauseTimer()
    {
        if (!_isRunning) return;
        if (_isPaused)
        {
            _timerEndTime = DateTime.Now + _pausedRemaining;
            _isPaused = false;
            PauseBtn.Content = "⏸  暂停";
            _timer.Start();
        }
        else
        {
            _pausedRemaining = _timerEndTime - DateTime.Now;
            if (_pausedRemaining < TimeSpan.Zero) _pausedRemaining = TimeSpan.Zero;
            _isPaused = true;
            _timer.Stop();
            PauseBtn.Content = "▶  继续";
        }
    }

    private void ResetTimer()
    {
        _timer.Stop();
        _isRunning = false;
        _isPaused = false;
        PauseBtn.Content = "⏸  暂停";
        StartBtn.IsEnabled = true;
        PauseBtn.IsEnabled = false;

        if (_currentIndex >= 0 && _currentIndex < _presets.Count)
        {
            _totalDuration = _presets[_currentIndex].Duration;
            UpdateTimerDisplay(_totalDuration);
        }
    }

    private void OnTimerFinished()
    {
        _timer.Stop();
        _isRunning = false;
        UpdateTimerDisplay(TimeSpan.Zero);

        if (AlertCb.IsChecked == true) ShowAlert();

        if (AutoNextCb.IsChecked == true)
        {
            var next = GetNextIndex();
            if (next >= 0) { SelectPreset(next); StartTimer(); }
            else { ResetTimer(); UpdateTimerDisplay(_totalDuration); }
        }
        else ResetTimer();
    }

    // ==================== 预设导航 ====================
    private int GetNextIndex()
    {
        if (_currentIndex + 1 < _presets.Count) return _currentIndex + 1;
        if (LoopCb.IsChecked == true) return 0;
        return -1;
    }

    private void SelectPreset(int index)
    {
        if (index < 0 || index >= _presets.Count) return;
        if (_currentIndex >= 0 && _currentIndex < _presets.Count)
            _presets[_currentIndex].IsCurrent = false;
        _currentIndex = index;
        var preset = _presets[index];
        preset.IsCurrent = true;
        _totalDuration = preset.Duration;
        UpdateTimerDisplay(_totalDuration);
        UpdateCurrentPhaseDisplay();
    }

    private void Preset_Click(object sender, MouseButtonEventArgs e)
    {
        if (_isRunning && !_isPaused) return;
        if (sender is Border border && border.DataContext is TimerPreset preset)
        {
            var idx = _presets.IndexOf(preset);
            if (idx >= 0) SelectPreset(idx);
        }
    }

    // ==================== 显示更新 ====================
    private void UpdateTimerDisplay(TimeSpan remaining)
    {
        var preset = _currentIndex >= 0 && _currentIndex < _presets.Count
            ? _presets[_currentIndex] : null;

        CountdownLabel.Text = $"{(int)remaining.TotalMinutes:D2}:{remaining.Seconds:D2}";

        if (_totalDuration > TimeSpan.Zero)
            TimerProgressBar.Value = 100.0 * remaining.TotalSeconds / _totalDuration.TotalSeconds;
        else TimerProgressBar.Value = 0;

        if (preset != null)
            TimerProgressBar.Foreground = new SolidColorBrush(
                (Color)ColorConverter.ConvertFromString(preset.TypeColor));

        var totalRemain = remaining;
        for (int i = _currentIndex + 1; i < _presets.Count; i++)
            totalRemain += _presets[i].Duration;
        ProgressDetailLabel.Text =
            $"第 {_currentIndex + 1} / {_presets.Count} 段  ·  总剩余 {(int)totalRemain.TotalHours:D2}:{totalRemain.Minutes:D2}:{totalRemain.Seconds:D2}";

        if (_miniWindow != null && preset != null)
        {
            var pct = _totalDuration > TimeSpan.Zero
                ? 100.0 * remaining.TotalSeconds / _totalDuration.TotalSeconds : 0;
            _miniWindow.UpdateDisplay(preset.TypeText,
                $"{(int)remaining.TotalMinutes:D2}:{remaining.Seconds:D2}",
                pct, preset.Type == TimerType.Work);
        }
    }

    private void UpdateCurrentPhaseDisplay()
    {
        if (_currentIndex < 0 || _currentIndex >= _presets.Count) return;
        var preset = _presets[_currentIndex];
        CurrentPhaseLabel.Text = preset.Type == TimerType.Work ? "🍅 工作中" : "☕ 休息中";
        CurrentPhaseLabel.Foreground = new SolidColorBrush(
            (Color)ColorConverter.ConvertFromString(preset.TypeColor));
        CurrentPresetName.Text = preset.Name;
        TimerProgressBar.Foreground = new SolidColorBrush(
            (Color)ColorConverter.ConvertFromString(preset.TypeColor));
    }

    private void ReindexPresets()
    {
        for (int i = 0; i < _presets.Count; i++)
            _presets[i].Index = i + 1;
    }

    // 预设管理 & 时长编辑方法 → MainWindow.Presets.cs (partial class)

    // ==================== 迷你窗口 ====================
    private void ToggleMini_Click(object sender, RoutedEventArgs e)
    {
        if (_miniWindow == null)
        {
            _miniWindow = new MiniWindow(this);
            _miniWindow.Closed += (s, ev) =>
            {
                _miniWindow = null;
                MiniBtn.Content = "📌 迷你窗口";
            };
            _miniWindow.Show();
            MiniBtn.Content = "📌 关闭迷你";
            if (_currentIndex >= 0 && _currentIndex < _presets.Count)
                UpdateTimerDisplay(_isRunning
                    ? _timerEndTime - DateTime.Now
                    : _presets[_currentIndex].Duration);
        }
        else
        {
            _miniWindow.Close();
            _miniWindow = null;
            MiniBtn.Content = "📌 迷你窗口";
        }
    }

    // ==================== 全屏提醒 ====================
    private void ShowAlert()
    {
        var alert = new AlertWindow();
        alert.EnableSound(SoundCb.IsChecked == true);
        if (SoundSelector.SelectedItem is SoundFile sf)
            alert.SetSoundFile(sf);
        var next = GetNextIndex();
        if (next >= 0 && next < _presets.Count)
        {
            var np = _presets[next];
            alert.SetNextInfo($"下一段：{np.TypeText}  {np.DurationText}", isAllDone: false);
        }
        else
            alert.SetNextInfo("全部计时完成！🎉", isAllDone: true);
        alert.ShowDialog();
    }

    // ==================== 按钮事件 ====================
    private void Start_Click(object sender, RoutedEventArgs e)
    {
        if (_presets.Count == 0)
        {
            MessageBox.Show("请先添加至少一个时段！", "番茄钟",
                MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }
        if (_currentIndex < 0 || _currentIndex >= _presets.Count)
            SelectPreset(0);
        if (_isPaused)
        {
            _totalDuration = _presets[_currentIndex].Duration;
            _timerEndTime = DateTime.Now + _totalDuration;
            _isPaused = false;
            PauseBtn.Content = "⏸  暂停";
        }
        StartTimer();
    }

    private void Pause_Click(object sender, RoutedEventArgs e) => PauseTimer();

    private void Reset_Click(object sender, RoutedEventArgs e)
    {
        ResetTimer();
        if (_currentIndex >= 0 && _currentIndex < _presets.Count)
        {
            _totalDuration = _presets[_currentIndex].Duration;
            UpdateTimerDisplay(_totalDuration);
            UpdateCurrentPhaseDisplay();
        }
    }

    // ==================== 保存 / 加载设置 ====================
    private void SavePresets_Click(object sender, RoutedEventArgs e)
    {
        if (_presets.Count == 0)
        {
            MessageBox.Show("当前无任何时段，请先添加。", "番茄钟",
                MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }
        var dialog = new SaveDialog { Owner = this };
        if (dialog.ShowDialog() == true && !string.IsNullOrWhiteSpace(dialog.ResultName))
        {
            var ok = PresetStorageService.Save(dialog.ResultName, _presets.ToList());
            if (ok)
                MessageBox.Show($"「{dialog.ResultName}」已保存！", "番茄钟",
                    MessageBoxButton.OK, MessageBoxImage.Information);
            else
                MessageBox.Show("保存失败：已达到 10 个上限，请先删除旧配置。", "番茄钟",
                    MessageBoxButton.OK, MessageBoxImage.Warning);
        }
    }

    private void LoadPresets_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new LoadDialog { Owner = this };
        if (dialog.ShowDialog() == true && dialog.SelectedPresets != null)
        {
            _presets.Clear();
            foreach (var dto in dialog.SelectedPresets)
                _presets.Add(dto.ToPreset());
            ReindexPresets();
            PresetListControl.ItemsSource = null;
            PresetListControl.ItemsSource = _presets;
            SelectPreset(0);
            UpdateCurrentPhaseDisplay();
        }
    }

    // ==================== 使用说明 ====================
    private void Help_Click(object sender, RoutedEventArgs e)
    {
        new HelpDialog { Owner = this }.ShowDialog();
    }

    // ==================== 彻底退出 ====================
    private void Exit_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new ExitDialog { Owner = this };
        if (dialog.ShowDialog() != true) return;

        if (dialog.Choice == "save")
        {
            var saveDlg = new SaveDialog { Owner = this };
            saveDlg.SetDefaultName($"我的番茄钟 {DateTime.Now:MM-dd HH:mm}");
            if (saveDlg.ShowDialog() == true && !string.IsNullOrWhiteSpace(saveDlg.ResultName))
            {
                PresetStorageService.Save(saveDlg.ResultName, _presets.ToList());
                PresetStorageService.Save("_auto_save", _presets.ToList());
            }
        }
        // "nosave" → 不保存任何内容，直接退出

        if (Application.Current is App app)
            app.ExitApp();
    }

    // ==================== 提示音选择 ====================
    private void SoundSelector_Changed(object sender, SelectionChangedEventArgs e)
    {
        if (SoundSelector.SelectedItem is SoundFile sf)
            _soundService.Select(sf.FileName);
    }

    // ==================== 窗口关闭 ====================
    private void Window_Closing(object? sender, System.ComponentModel.CancelEventArgs e)
    {
        if (ForceClose)
        {
            _timer.Stop();
            _miniWindow?.Close();
            _soundService.Dispose();
            return;
        }
        e.Cancel = true;
        Hide();
        if (Application.Current is App app)
            app.HideMainWindow();
    }
}
