using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Windows.Media;
using System.Windows.Threading;
using PomodoroTimer.Models;

namespace PomodoroTimer.Services;

/// <summary>
/// 提示音播放服务 — 管理音频文件列表与循环播放
/// </summary>
public class SoundService : IDisposable
{
    private MediaPlayer? _player;
    private bool _isPlaying;
    private bool _loop;

    /// <summary>所有可用的提示音文件</summary>
    public List<SoundFile> Sounds { get; } = new();

    /// <summary>当前选中的提示音</summary>
    public SoundFile? CurrentSound { get; private set; }

    /// <summary>是否正在播放</summary>
    public bool IsPlaying => _isPlaying;

    public SoundService()
    {
        LoadSounds();
    }

    /// <summary>扫描输出目录中的音频文件并注册</summary>
    private void LoadSounds()
    {
        var baseDir = AppDomain.CurrentDomain.BaseDirectory;
        var known = new Dictionary<string, (string name, string cat, double dur)>
        {
            ["提示音1.wav"] = ("🔔 提示音 1", "提示音", 16.3),
            ["提示音2.wav"] = ("🔔 提示音 2", "提示音", 1.7),
            ["提示音3.wav"] = ("🔔 提示音 3", "提示音", 2.0),
            ["音乐1.wav"]  = ("🎵 音乐 1",  "音乐", 34.5),
            ["音乐2.mp3"]  = ("🎵 音乐 2",  "音乐", 196.4),
            ["音乐3.wav"]  = ("🎵 音乐 3",  "音乐", 103.0),
        };

        foreach (var kv in known)
        {
            var path = Path.Combine(baseDir, kv.Key);
            if (File.Exists(path))
            {
                Sounds.Add(new SoundFile
                {
                    FileName = kv.Key,
                    Name = kv.Value.name,
                    Category = kv.Value.cat,
                    DurationSeconds = kv.Value.dur
                });
            }
        }
    }

    /// <summary>选择提示音（按文件名）</summary>
    public void Select(string? fileName)
    {
        CurrentSound = Sounds.FirstOrDefault(s => s.FileName == fileName);
    }

    /// <summary>开始循环播放（在后台线程调用）</summary>
    public void PlayLoop()
    {
        if (CurrentSound == null) return;
        Stop();
        _loop = true;
        PlayOnce();
    }

    /// <summary>播放一次</summary>
    private void PlayOnce()
    {
        if (CurrentSound == null) return;
        try
        {
            var path = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, CurrentSound.FileName);
            if (!File.Exists(path)) return;

            _player = new MediaPlayer();
            _player.MediaEnded += OnMediaEnded;
            _player.MediaFailed += (_, _) => Stop();
            _player.Open(new Uri(path));
            _player.Play();
            _isPlaying = true;
        }
        catch
        {
            _isPlaying = false;
        }
    }

    private void OnMediaEnded(object? sender, EventArgs e)
    {
        if (_loop && _isPlaying)
        {
            // 重新播放
            _player?.Close();
            _player?.Open(new Uri(Path.Combine(
                AppDomain.CurrentDomain.BaseDirectory, CurrentSound!.FileName)));
            _player?.Play();
        }
        else
        {
            _isPlaying = false;
        }
    }

    /// <summary>停止播放</summary>
    public void Stop()
    {
        _loop = false;
        _isPlaying = false;
        if (_player != null)
        {
            _player.MediaEnded -= OnMediaEnded;
            _player.Stop();
            _player.Close();
            _player = null;
        }
    }

    public void Dispose()
    {
        Stop();
    }
}
