using System.Drawing;
using System.Runtime.InteropServices;
using System.Windows;
using System.Windows.Interop;

namespace PomodoroTimer;

/// <summary>
/// 轻量级系统托盘图标 — 通过 Shell_NotifyIcon P/Invoke 实现
/// </summary>
public sealed class TaskbarIcon : IDisposable
{
    private const int WM_TRAYICON = 0x8001;
    private const int WM_RBUTTONUP = 0x0205;
    private const int WM_LBUTTONDBLCLK = 0x0203;

    private NotifyIconData _data;
    private readonly HwndSource _hwndSource;
    private bool _disposed;

    public event Action? DoubleClick;
    public event Action? ShowRequested;
    public event Action? ExitRequested;

    public TaskbarIcon(Icon icon, string tooltip)
    {
        _data = new NotifyIconData();
        var hwnd = new HwndSource(0, 0, 0, 0, 0, "TrayHost", IntPtr.Zero);
        _hwndSource = hwnd;
        _hwndSource.AddHook(WndProc);

        _data.cbSize = (uint)Marshal.SizeOf(typeof(NotifyIconData));
        _data.hWnd = hwnd.Handle;
        _data.uID = 1;
        _data.uFlags = NIF.ICON | NIF.MESSAGE | NIF.TIP | NIF.SHOWTIP;
        _data.uCallbackMessage = WM_TRAYICON;
        _data.hIcon = icon.Handle;
        _data.szTip = tooltip;

        Shell_NotifyIcon(NIM.ADD, ref _data);
    }

    /// <summary>更新提示文字</summary>
    public void SetTooltip(string text)
    {
        _data.szTip = text;
        _data.uFlags = NIF.TIP;
        Shell_NotifyIcon(NIM.MODIFY, ref _data);
    }

    private IntPtr WndProc(IntPtr hwnd, int msg, IntPtr wParam, IntPtr lParam, ref bool handled)
    {
        if (msg == WM_TRAYICON)
        {
            var mouseMsg = lParam.ToInt32() & 0xFFFF;
            if (mouseMsg == WM_LBUTTONDBLCLK)
                DoubleClick?.Invoke();
            else if (mouseMsg == WM_RBUTTONUP)
                ShowContextMenu();
        }
        return IntPtr.Zero;
    }

    private void ShowContextMenu()
    {
        var menu = new System.Windows.Controls.ContextMenu();
        var showItem = new System.Windows.Controls.MenuItem { Header = "显示主窗口" };
        showItem.Click += (_, _) => ShowRequested?.Invoke();
        menu.Items.Add(showItem);
        menu.Items.Add(new System.Windows.Controls.Separator());
        var exitItem = new System.Windows.Controls.MenuItem { Header = "退出" };
        exitItem.Click += (_, _) => ExitRequested?.Invoke();
        menu.Items.Add(exitItem);

        // 获取鼠标位置并显示菜单
        GetCursorPos(out var pt);
        menu.IsOpen = true;

        // 强制布局后调整菜单位置
        menu.HorizontalOffset = pt.X / DpiScale();
        menu.VerticalOffset = pt.Y / DpiScale();
    }

    [DllImport("user32.dll")]
    private static extern bool GetCursorPos(out POINT lpPoint);

    private static double DpiScale()
    {
        var source = PresentationSource.FromVisual(Application.Current.MainWindow);
        return source?.CompositionTarget?.TransformToDevice.M11 ?? 1.0;
    }

    // ==================== P/Invoke 定义 ====================

    [DllImport("shell32.dll")]
    private static extern bool Shell_NotifyIcon(NIM dwMessage, ref NotifyIconData lpData);

    private enum NIM : uint { ADD = 0, MODIFY = 1, DELETE = 2 }

    [Flags]
    private enum NIF : uint
    {
        MESSAGE = 0x01,
        ICON = 0x02,
        TIP = 0x04,
        STATE = 0x08,
        SHOWTIP = 0x80,
    }

    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Auto)]
    private struct NotifyIconData
    {
        public uint cbSize;
        public IntPtr hWnd;
        public uint uID;
        public NIF uFlags;
        public uint uCallbackMessage;
        public IntPtr hIcon;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)]
        public string szTip;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct POINT { public int X; public int Y; }

    // ==================== IDisposable ====================

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        Shell_NotifyIcon(NIM.DELETE, ref _data);
        _hwndSource.Dispose();
    }
}
