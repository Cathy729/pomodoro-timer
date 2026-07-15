using System.Windows;
using System.Windows.Input;

namespace PomodoroTimer;

public partial class SaveDialog : Window
{
    public string ResultName { get; private set; } = "";

    public SaveDialog()
    {
        InitializeComponent();
        Loaded += (_, _) => NameBox.Focus();
    }

    /// <summary>预填默认名称</summary>
    public void SetDefaultName(string name)
    {
        NameBox.Text = name;
        NameBox.SelectAll();
    }

    private void Confirm_Click(object sender, RoutedEventArgs e)
    {
        var name = NameBox.Text.Trim();
        if (string.IsNullOrWhiteSpace(name))
        {
            HintLabel.Text = "⚠ 名称不能为空";
            HintLabel.Foreground = System.Windows.Media.Brushes.IndianRed;
            return;
        }
        ResultName = name;
        DialogResult = true;
        Close();
    }

    private void Cancel_Click(object sender, RoutedEventArgs e)
    {
        DialogResult = false;
        Close();
    }

    private void NameBox_PreviewKeyDown(object sender, KeyEventArgs e)
    {
        if (e.Key == Key.Enter)
            Confirm_Click(sender, e);
    }
}
