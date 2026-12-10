param(
    [string]$DotNet = 'dotnet',
    [switch]$SmokeTest
)

$ErrorActionPreference = 'Stop'
$project = Join-Path $PSScriptRoot 'FullySparksRPG-M.csproj'
[xml]$configuration = Get-Content -Raw -LiteralPath $project
$version = $configuration.Project.PropertyGroup.Version
$publish = Join-Path $PSScriptRoot 'bin/pc-publish'
$dist = Join-Path $PSScriptRoot 'bin/dist'
$exe = Join-Path $dist "FullySparksRPG-M_${version}_Windows_x64.exe"
$zip = Join-Path $dist "FullySparksRPG-M_${version}_Windows_Portable.zip"

& $DotNet publish $project -c Release -o $publish
if ($LASTEXITCODE -ne 0) { throw "Windows publish failed ($LASTEXITCODE)." }

New-Item -ItemType Directory -Force $dist | Out-Null
Copy-Item -LiteralPath (Join-Path $publish 'FullySparksRPG-M.exe') -Destination $exe -Force

if ($SmokeTest) {
    $testProfile = Join-Path ([System.IO.Path]::GetTempPath()) "SparksRPG-$([guid]::NewGuid())"
    foreach ($phase in 'write', 'read') {
        $process = Start-Process -FilePath $exe -ArgumentList "--smoke $phase `"$testProfile`"" -PassThru -WindowStyle Hidden
        if (!$process.WaitForExit(60000)) {
            $process.Kill()
            throw "Windows smoke test timed out ($phase)."
        }
        if ($process.ExitCode -ne 0) { throw "Windows smoke test failed ($phase, exit $($process.ExitCode))." }
    }
}

Compress-Archive -LiteralPath @($exe, (Join-Path $PSScriptRoot 'README.md')) -DestinationPath $zip -Force
