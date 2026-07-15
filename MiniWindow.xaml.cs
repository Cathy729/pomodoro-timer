using System;
using System.Windows;
using System.Windows.Input;
using System.Windows.Media;

namespace PomodoroTimer;

/// <summary>
/// 迷你悬浮窗 — 始终置顶，不受主窗口最小化影响。
/// 拖拽手柄（⋮⋮ 区域）可移动，双击任意位置恢复主窗口。
/// </summary>
public partial class MiniWindow : Window
{
    /// <summary>主窗口引用（不设 Owner，避免跟随最小化）</summary>
    private readonly MainWindow _mainWindow;

    public MiniWindow(MainWindow mainWindow)
    {
        InitializeComponent();
        _mainWindow = mainWindow;

        Loaded += (s, e) =>
        {
            var screen = SystemParameters.WorkArea;
            Left = screen.Right - Width - 20;
            Top = screen.Bottom - Height - 60;
        };
    }

    /// <summary>更新迷你窗口显示</summary>
    public void UpdateDisplay(string typeText, string timeText, double progressPercent, bool isWork)
    {
        TypeLabel.Text = typeText;
        TimeLabel.Text = timeText;
        MiniProgress.Value = Math.Clamp(progressPercent, 0, 100);

        var color = isWork ? "#E74C3C" : "#3498DB";
        TypeLabel.Foreground = new SolidColorBrush(
            (Color)ColorConverter.ConvertFromString(color));
        MiniProgress.Foreground = new SolidColorBrush(
            (Color)ColorConverter.ConvertFromString(color));
        IconLabel.Text = isWork ? "🍅" : "☕";
    }

    /// <summary>拖拽手柄 — 单击拖动迷你窗口</summary>
    private void DragHandle_MouseLeftButtonDown(object sender, MouseButtonEventArgs e)
    {
        DragMove();
    }

    /// <summary>双击任意位置 — 恢复并激活主窗口</summary>
    private void Window_MouseDoubleClick(object sender, MouseButtonEventArgs e)
    {
        // 通过 Application 恢复（支持隐藏到托盘状态）
        if (System.Windows.Application.Current is App app)
            app.ShowMainWindow();
        else
        {
            // 回退：直接操作窗口
            if (_mainWindow.WindowState == WindowState.Minimized)
                _mainWindow.WindowState = WindowState.Normal;
            if (_mainWindow.Visibility != Visibility.Visible)
                _mainWindow.Show();
            _mainWindow.Activate();
        }
    }
}
