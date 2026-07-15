using System;
using System.IO;
using System.Threading;
using System.Threading.Tasks;
using System.Windows;
using System.Windows.Input;
using System.Windows.Media;
using PomodoroTimer.Models;

namespace PomodoroTimer;

/// <summary>
/// 全屏强制提醒窗口 — 点击或按键关闭，循环播放选中的提示音
/// </summary>
public partial class AlertWindow : Window
{
    private CancellationTokenSource? _cts;
    private bool _playSound;
    private SoundFile? _soundFile;
    private MediaPlayer? _mediaPlayer;

    public AlertWindow()
    {
        InitializeComponent();
        Loaded += (s, e) =>
        {
            Activate();
            Focus();
            if (_playSound)
                StartSoundLoop();
        };
        Closed += (s, e) => StopSound();
    }

    /// <summary>设置下一段提示文本 + 闪烁文字</summary>
    public void SetNextInfo(string text, bool isAllDone)
    {
        NextLabel.Text = text;
        DismissHint.Text = isAllDone ? "单击鼠标退出" : "单击鼠标进入下一阶段";
    }

    /// <summary>是否播放循环提示音</summary>
    public void EnableSound(bool enable)
    {
        _playSound = enable;
    }

    /// <summary>设置要播放的提示音文件</summary>
    public void SetSoundFile(SoundFile sf)
    {
        _soundFile = sf;
    }

    private void StartSoundLoop()
    {
        if (_soundFile == null)
        {
            // 回退：如果没有音频文件，使用系统蜂鸣
            FallbackBeep();
            return;
        }

        var path = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, _soundFile.FileName);
        if (!File.Exists(path))
        {
            FallbackBeep();
            return;
        }

        try
        {
            _mediaPlayer = new MediaPlayer();
            _mediaPlayer.MediaEnded += OnMediaEnded;
            _mediaPlayer.MediaFailed += (_, _) => FallbackBeep();
            _mediaPlayer.Open(new Uri(path));
            _mediaPlayer.Play();
        }
        catch
        {
            FallbackBeep();
        }
    }

    private void OnMediaEnded(object? sender, EventArgs e)
    {
        // 循环播放：重新打开同一文件
        if (_mediaPlayer == null || _soundFile == null) return;
        try
        {
            var path = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, _soundFile.FileName);
            _mediaPlayer.Open(new Uri(path));
            _mediaPlayer.Play();
        }
        catch { }
    }

    /// <summary>回退方案：系统蜂鸣</summary>
    private void FallbackBeep()
    {
        _cts = new CancellationTokenSource();
        var token = _cts.Token;
        Task.Run(() =>
        {
            while (!token.IsCancellationRequested)
            {
                Console.Beep(800, 180);
                if (token.IsCancellationRequested) break;
                Thread.Sleep(60);
                Console.Beep(1100, 250);
                if (token.IsCancellationRequested) break;
                Thread.Sleep(400);
            }
        }, token);
    }

    private void StopSound()
    {
        _cts?.Cancel();
        _cts?.Dispose();
        _cts = null;

        if (_mediaPlayer != null)
        {
            _mediaPlayer.MediaEnded -= OnMediaEnded;
            _mediaPlayer.Stop();
            _mediaPlayer.Close();
            _mediaPlayer = null;
        }
    }

    private void Window_MouseLeftButtonDown(object sender, MouseButtonEventArgs e)
    {
        Close();
    }

    private void Window_KeyDown(object sender, KeyEventArgs e)
    {
        Close();
    }
}
