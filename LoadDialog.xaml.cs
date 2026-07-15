using System.Windows;
using System.Windows.Input;
using PomodoroTimer.Models;
using PomodoroTimer.Services;

namespace PomodoroTimer;

public partial class LoadDialog : Window
{
    /// <summary>用户选中的预设数据（null 表示未选择）</summary>
    public List<PresetDto>? SelectedPresets { get; private set; }

    public LoadDialog()
    {
        InitializeComponent();
        RefreshList();
    }

    private void RefreshList()
    {
        var all = PresetStorageService.LoadAll();
        SavedList.ItemsSource = all;
        EmptyHint.Visibility = all.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
        CountHint.Text = $"{all.Count} / 10 个配置";
    }

    private void Item_Click(object sender, MouseButtonEventArgs e)
    {
        if (sender is System.Windows.Controls.Border border
            && border.DataContext is SavedPresetCollection saved)
        {
            SelectedPresets = saved.Presets;
            DialogResult = true;
            Close();
        }
    }

    private void Delete_Click(object sender, RoutedEventArgs e)
    {
        if (sender is System.Windows.Controls.Button btn
            && btn.Tag is SavedPresetCollection saved)
        {
            PresetStorageService.Delete(saved.Name);
            RefreshList();
        }
    }

    private void Close_Click(object sender, RoutedEventArgs e)
    {
        DialogResult = false;
        Close();
    }
}
