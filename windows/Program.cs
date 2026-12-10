using System.Reflection;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace FullySparksRPG;

internal static class Program
{
    [STAThread]
    private static int Main(string[] args)
    {
        ApplicationConfiguration.Initialize();
        var profile = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "FullySparksRPG-M", "WebView2");

        // Smoke tests use an explicit, disposable profile.
        string? smoke = null;
        if (args is ["--smoke", "write" or "read", _])
        {
            smoke = args[1];
            profile = Path.GetFullPath(args[2]);
        }

        using var game = new GameWindow(profile, smoke);
        Application.Run(game);
        return game.ExitCode;
    }
}

internal sealed class GameWindow : Form
{
    private const string Origin = "https://fullysparksrpg.invalid";
    private const string EntryPoint = Origin + "/index.html";
    private readonly WebView2 view = new() { Dock = DockStyle.Fill };
    private Rectangle restoreBounds;
    private FormWindowState restoreState;
    private bool fullscreen;

    public int ExitCode { get; private set; }

    public GameWindow(string profile, string? smoke)
    {
        Text = "FullySparksRPG-M";
        ClientSize = new Size(960, 800);
        MinimumSize = new Size(480, 360);
        StartPosition = FormStartPosition.CenterScreen;
        Controls.Add(view);
        Shown += async (_, _) =>
        {
            try
            {
                await StartGameAsync(profile, smoke);
            }
            catch (Exception error)
            {
                Fail(error.Message, smoke);
            }
        };
    }

    private async Task StartGameAsync(string profile, string? smoke)
    {
        var environment = await CoreWebView2Environment.CreateAsync(userDataFolder: profile);
        await view.EnsureCoreWebView2Async(environment);
        var browser = view.CoreWebView2;
        browser.Settings.AreBrowserAcceleratorKeysEnabled = false;
        browser.Settings.AreDefaultContextMenusEnabled = false;
        browser.Settings.AreDevToolsEnabled = false;
        browser.Settings.IsStatusBarEnabled = false;
        browser.NavigationStarting += (_, request) => request.Cancel = request.Uri != EntryPoint;
        browser.NewWindowRequested += (_, request) => request.Handled = true;
        browser.AddWebResourceRequestedFilter("*", CoreWebView2WebResourceContext.All,
            CoreWebView2WebResourceRequestSourceKinds.All);
        browser.WebResourceRequested += (_, request) =>
        {
            (string? asset, string? contentType) = request.Request.Uri switch
            {
                EntryPoint => ("game.html", "text/html; charset=utf-8"),
                Origin + "/resources/ads/house-ads.js" => ("house-ads.js", "text/javascript; charset=utf-8"),
                _ => (null, null)
            };

            if (asset is null)
            {
                request.Response = environment.CreateWebResourceResponse(null, 404, "Not Found", "");
                return;
            }

            var stream = Assembly.GetExecutingAssembly().GetManifestResourceStream(asset);
            request.Response = environment.CreateWebResourceResponse(stream, 200, "OK",
                $"Content-Type: {contentType}\r\n" +
                "Content-Security-Policy: default-src 'none'; script-src 'self' 'unsafe-inline'; " +
                "style-src 'unsafe-inline'; img-src 'self' data:; connect-src 'none'; base-uri 'none'");
        };

        browser.WebMessageReceived += (_, message) =>
        {
            if (message.Source != EntryPoint) return;
            switch (message.TryGetWebMessageAsString())
            {
                case "toggle-fullscreen":
                    SetFullscreen(!fullscreen);
                    break;
                case "exit-fullscreen":
                    SetFullscreen(false);
                    break;
            }
        };

        // Keep desktop shortcuts scoped to the Windows host.
        await browser.AddScriptToExecuteOnDocumentCreatedAsync("""
            window.addEventListener('keydown', event => {
                if (event.code !== 'F11' && event.code !== 'Escape') return;
                if (event.code === 'F11') event.preventDefault();
                if (!event.repeat) chrome.webview.postMessage(
                    event.code === 'F11' ? 'toggle-fullscreen' : 'exit-fullscreen');
            }, true);
            """);

        browser.NavigationCompleted += async (_, result) =>
        {
            try
            {
                if (!result.IsSuccess) throw new InvalidOperationException($"Game failed to load ({result.WebErrorStatus}).");
                if (smoke is not null)
                {
                    await SmokeTestAsync(smoke);
                    Close();
                }
            }
            catch (Exception error)
            {
                Fail(error.Message, smoke);
            }
        };
        browser.Navigate(EntryPoint);
    }

    private void SetFullscreen(bool enabled)
    {
        if (fullscreen == enabled) return;
        fullscreen = enabled;

        if (enabled)
        {
            var monitor = Screen.FromControl(this);
            restoreState = WindowState;
            restoreBounds = WindowState == FormWindowState.Normal ? Bounds : RestoreBounds;
            WindowState = FormWindowState.Normal;
            FormBorderStyle = FormBorderStyle.None;
            Bounds = monitor.Bounds;
        }
        else
        {
            FormBorderStyle = FormBorderStyle.Sizable;
            Bounds = restoreBounds;
            WindowState = restoreState;
        }
    }

    private async Task SmokeTestAsync(string phase)
    {
        var loaded = await view.ExecuteScriptAsync("""
            document.querySelector('#place').textContent === 'Lantern Post' &&
            !!document.querySelector('#actions button') &&
            typeof WompGameTransitions === 'undefined'
            """);
        if (loaded != "true") throw new InvalidOperationException("Game startup check failed.");

        SetFullscreen(true);
        if (FormBorderStyle != FormBorderStyle.None || Bounds != Screen.FromControl(this).Bounds)
            throw new InvalidOperationException("Fullscreen check failed.");
        SetFullscreen(false);
        if (FormBorderStyle != FormBorderStyle.Sizable || Bounds != restoreBounds)
            throw new InvalidOperationException("Window restoration check failed.");

        var saved = await view.ExecuteScriptAsync(phase == "write" ? """
            (() => {
                const difficulty = document.querySelector('#difficulty');
                difficulty.value = 'Hard';
                difficulty.dispatchEvent(new Event('change'));
                document.querySelector('#actions button').click();
                return document.querySelector('#place').textContent === 'Fork in the road' &&
                    JSON.parse(localStorage.getItem('emberProgress')).difficulty === 'Hard';
            })()
            """ : """
            document.querySelector('#difficulty').value === 'Hard' &&
            JSON.parse(localStorage.getItem('emberProgress')).difficulty === 'Hard'
            """);
        if (saved != "true") throw new InvalidOperationException($"Save {phase} check failed.");
    }

    private void Fail(string message, string? smoke)
    {
        ExitCode = 1;
        if (smoke is null)
            MessageBox.Show(this, message + "\n\nCheck that Microsoft Edge WebView2 Runtime is installed.",
                Text, MessageBoxButtons.OK, MessageBoxIcon.Error);
        else
            Console.Error.WriteLine(message);
        Close();
    }
}
