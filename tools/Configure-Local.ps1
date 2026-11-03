param([string]$SdkPath)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot

# Work around Gradle 9.5 worker arg-file encoding on Windows without new tools.
if (-not ('WeatherWear.NativePath' -as [type])) {
    Add-Type @'
using System.Text;
using System.Runtime.InteropServices;
namespace WeatherWear {
    public static class NativePath {
        [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
        public static extern uint GetShortPathName(string longPath, StringBuilder shortPath, uint length);
    }
}
'@
}
$shortBuffer = [System.Text.StringBuilder]::new(32768)
$result = [WeatherWear.NativePath]::GetShortPathName($projectRoot, $shortBuffer, 32768)
$settings = @{}
$settingsPath = Join-Path $projectRoot 'local.properties'
if (Test-Path -LiteralPath $settingsPath) {
    foreach ($line in Get-Content -LiteralPath $settingsPath) {
        if ($line -match '^([^#!][^=]*)=(.*)$') { $settings[$matches[1]] = $matches[2] }
    }
}
if (-not $SdkPath) {
    $SdkPath = if ($settings.ContainsKey('sdk.dir')) { $settings['sdk.dir'] } else { "$env:LOCALAPPDATA/Android/Sdk" }
}
if (-not (Test-Path -LiteralPath $SdkPath -PathType Container)) {
    throw 'Android SDK не найден. Передайте существующий путь параметром -SdkPath.'
}
$settings['sdk.dir'] = ([System.IO.Path]::GetFullPath($SdkPath)).Replace('\', '/')
if ($result -gt 0 -and $shortBuffer.ToString() -notmatch '[^\x00-\x7F]') {
    $settings['windows.testProjectDir'] = $shortBuffer.ToString().Replace('\', '/')
} else {
    Write-Warning 'Короткий ASCII-путь недоступен. Для тестов Gradle 9.5 может потребоваться путь без русских букв.'
}

# Java .properties requires escaping non-ASCII characters.
$lines = foreach ($key in $settings.Keys | Sort-Object) {
    $value = -join ($settings[$key].ToCharArray() | ForEach-Object {
        if ([int]$_ -gt 127) { '\u{0:x4}' -f [int]$_ } else { [string]$_ }
    })
    "$key=$value"
}
Set-Content -LiteralPath $settingsPath -Value $lines -Encoding ascii
Write-Output 'Локальные пути настроены. Ничего не скачивалось.'
