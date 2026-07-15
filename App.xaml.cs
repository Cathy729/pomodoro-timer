using System.Drawing;
using System.Windows;

namespace PomodoroTimer;

public partial class App : Application
{
    private TaskbarIcon? _trayIcon;
    private MainWindow? _mainWindow;

    protected override void OnStartup(StartupEventArgs e)
    {
        base.OnStartup(e);

        // ========== 系统托盘图标 ==========
        // 从 exe 自身提取图标（兼容单文件发布）
        var exePath = Environment.ProcessPath ?? "";
        var icon = System.IO.File.Exists(exePath)
            ? Icon.ExtractAssociatedIcon(exePath)
            : SystemIcons.Application;
        if (icon != null)
        {
            _trayIcon = new TaskbarIcon(icon, "番茄钟");
            _trayIcon.DoubleClick += ShowMainWindow;
            _trayIcon.ShowRequested += ShowMainWindow;
            _trayIcon.ExitRequested += ExitApp;
        }

        // ========== 创建主窗口 ==========
        _mainWindow = new MainWindow();
        _mainWindow.Show();
    }

    /// <summary>显示/恢复主窗口</summary>
    public void ShowMainWindow()
    {
        if (_mainWindow == null)
        {
            _mainWindow = new MainWindow();
            _mainWindow.Closed += (_, _) => _mainWindow = null;
        }
        if (_mainWindow.WindowState == WindowState.Minimized)
            _mainWindow.WindowState = WindowState.Normal;
        _mainWindow.Show();
        _mainWindow.Activate();
    }

    /// <summary>隐藏主窗口到托盘</summary>
    public void HideMainWindow()
    {
        _mainWindow?.Hide();
    }

    /// <summary>彻底退出</summary>
    public void ExitApp()
    {
        _trayIcon?.Dispose();
        _trayIcon = null;

        if (_mainWindow != null)
        {
            _mainWindow.ForceClose = true;
            _mainWindow.Close();
        }
        Shutdown();
    }

    protected override void OnExit(ExitEventArgs e)
    {
        _trayIcon?.Dispose();
        base.OnExit(e);
    }
}
