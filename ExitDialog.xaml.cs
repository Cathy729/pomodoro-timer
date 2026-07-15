using System.Windows;

namespace PomodoroTimer;

/// <summary>
/// 退出确认对话框 — 三选项：不保存退出 / 保存并退出 / 返回
/// </summary>
public partial class ExitDialog : Window
{
    /// <summary>用户选择："nosave" | "save" | "cancel"</summary>
    public string Choice { get; private set; } = "cancel";

    public ExitDialog()
    {
        InitializeComponent();
    }

    private void ExitNoSave_Click(object sender, RoutedEventArgs e)
    {
        Choice = "nosave";
        DialogResult = true;
        Close();
    }

    private void ExitSave_Click(object sender, RoutedEventArgs e)
    {
        Choice = "save";
        DialogResult = true;
        Close();
    }

    private void Cancel_Click(object sender, RoutedEventArgs e)
    {
        Choice = "cancel";
        DialogResult = false;
        Close();
    }
}
