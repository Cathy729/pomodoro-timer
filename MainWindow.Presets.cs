using System;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using PomodoroTimer.Models;

namespace PomodoroTimer;

/// <summary>
/// MainWindow partial — 预设管理 & 时长编辑
/// </summary>
public partial class MainWindow
{
    // ==================== 预设管理（按钮事件） ====================
    private void AddPreset_Click(object sender, RoutedEventArgs e)
    {
        var preset = new TimerPreset
        {
            Name = $"时段 {_presets.Count + 1}",
            Duration = TimeSpan.FromMinutes(25),
            Type = _presets.Count % 2 == 0 ? TimerType.Work : TimerType.Break
        };
        _presets.Add(preset);
        ReindexPresets();
        PresetListControl.ItemsSource = null;
        PresetListControl.ItemsSource = _presets;
        UpdateProgressDisplay();
    }

    private void DeletePreset_Click(object sender, RoutedEventArgs e)
    {
        if (sender is Button btn && btn.Tag is TimerPreset preset)
        {
            var idx = _presets.IndexOf(preset);
            var wasCurrent = preset.IsCurrent;
            _presets.Remove(preset);
            ReindexPresets();
            PresetListControl.ItemsSource = null;
            PresetListControl.ItemsSource = _presets;

            if (_presets.Count == 0)
            {
                _currentIndex = -1;
                CountdownLabel.Text = "--:--";
            }
            else if (wasCurrent)
            {
                SelectPreset(Math.Min(idx, _presets.Count - 1));
            }
            else if (_currentIndex > idx)
            {
                _currentIndex--;
                _presets[_currentIndex].IsCurrent = true;
            }
            if (!_isRunning && _currentIndex >= 0 && _currentIndex < _presets.Count)
            {
                _totalDuration = _presets[_currentIndex].Duration;
                UpdateTimerDisplay(_totalDuration);
            }
            UpdateCurrentPhaseDisplay();
            UpdateProgressDisplay();
        }
    }

    private void ToggleType_Click(object sender, RoutedEventArgs e)
    {
        if (sender is Button btn && btn.DataContext is TimerPreset preset)
        {
            preset.Type = preset.Type == TimerType.Work ? TimerType.Break : TimerType.Work;
            UpdateCurrentPhaseDisplay();
            UpdateProgressDisplay();
        }
    }

    public void UpdateProgressDisplay()
    {
        if (_currentIndex >= 0 && _currentIndex < _presets.Count && !_isRunning)
        {
            _totalDuration = _presets[_currentIndex].Duration;
            UpdateTimerDisplay(_totalDuration);
        }
    }

    // ==================== 时长编辑 ====================
    private void Duration_GotFocus(object sender, RoutedEventArgs e)
    {
        if (sender is TextBox tb) tb.SelectAll();
    }

    private void Duration_LostFocus(object sender, RoutedEventArgs e)
    {
        if (sender is TextBox tb)
        {
            var preset = GetPresetFromSender(tb);
            if (preset == null) return;
            if (TryParseDuration(tb.Text, out var ts))
            {
                preset.Duration = ts;
                tb.Text = preset.DurationText;
            }
            else tb.Text = preset.DurationText;
            if (!_isRunning) UpdateProgressDisplay();
        }
    }

    private void Duration_PreviewMouseWheel(object sender, MouseWheelEventArgs e)
    {
        e.Handled = true;
        if (sender is TextBox tb)
        {
            var preset = GetPresetFromSender(tb);
            if (preset == null) return;
            AdjustDuration(preset, e.Delta > 0 ? 1 : -1);
            tb.Text = preset.DurationText;
            if (!_isRunning) UpdateProgressDisplay();
        }
    }

    private void Duration_PreviewKeyDown(object sender, KeyEventArgs e)
    {
        if (sender is TextBox tb)
        {
            var preset = GetPresetFromSender(tb);
            if (preset == null) return;
            if (e.Key == Key.Up)
            { e.Handled = true; AdjustDuration(preset, 1); tb.Text = preset.DurationText; if (!_isRunning) UpdateProgressDisplay(); }
            else if (e.Key == Key.Down)
            { e.Handled = true; AdjustDuration(preset, -1); tb.Text = preset.DurationText; if (!_isRunning) UpdateProgressDisplay(); }
        }
    }

    private void DurationUp_Click(object sender, RoutedEventArgs e)
    {
        if (sender is Button btn && btn.Tag is TimerPreset preset)
        {
            AdjustDuration(preset, 1);
            PresetListControl.ItemsSource = null;
            PresetListControl.ItemsSource = _presets;
            if (!_isRunning) UpdateProgressDisplay();
        }
    }

    private void DurationDown_Click(object sender, RoutedEventArgs e)
    {
        if (sender is Button btn && btn.Tag is TimerPreset preset)
        {
            AdjustDuration(preset, -1);
            PresetListControl.ItemsSource = null;
            PresetListControl.ItemsSource = _presets;
            if (!_isRunning) UpdateProgressDisplay();
        }
    }

    // ==================== 时长编辑辅助 ====================
    private static TimerPreset? GetPresetFromSender(FrameworkElement element)
    {
        if (element.Tag is TimerPreset preset) return preset;
        return element.DataContext as TimerPreset;
    }

    private static void AdjustDuration(TimerPreset preset, int deltaMinutes)
    {
        var total = (int)preset.Duration.TotalMinutes + deltaMinutes;
        preset.Duration = TimeSpan.FromMinutes(Math.Clamp(total, 1, 120));
    }

    private static bool TryParseDuration(string text, out TimeSpan result)
    {
        result = TimeSpan.Zero;
        if (string.IsNullOrWhiteSpace(text)) return false;
        if (text.Contains(':') && TimeSpan.TryParseExact(text.Trim(),
            new[] { @"m\:ss", @"mm\:ss" }, null, out result))
            return true;
        if (int.TryParse(text.Trim(), out var m) && m > 0)
        { result = TimeSpan.FromMinutes(m); return true; }
        return false;
    }
}
