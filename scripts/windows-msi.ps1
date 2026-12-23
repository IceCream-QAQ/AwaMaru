# SPDX-License-Identifier: GPL-3.0-or-later
# Build a standalone x64 MSI, then check an administrative extract (no installation).
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$out = Join-Path $root 'artifacts\win-x64'
$payload = Join-Path $out 'AwA丸子头'
$msi = Join-Path $out 'AwaMaru-windows-amd64.msi'
$temp = Join-Path ([IO.Path]::GetTempPath()) ('awamaru-' + [guid]::NewGuid())
New-Item -ItemType Directory -Path $temp | Out-Null
$version = ([xml](Get-Content -Raw -LiteralPath "$root\App\AwaMaru.csproj")).Project.PropertyGroup.Version
$icon = Join-Path $root 'assets\AwaMaru.ico'

dotnet tool install wix --version 5.0.2 --allow-roll-forward --tool-path "$temp\wix"
if ($LASTEXITCODE) { throw 'WiX setup failed' }
& "$temp\wix\wix.exe" build "$PSScriptRoot\windows.wxs" -arch x64 -pdbtype none `
    -d "AppVersion=$version" -d "Payload=$payload" -d "AppIcon=$icon" -o $msi
if ($LASTEXITCODE) { throw 'MSI build failed' }

$extract = Join-Path $temp 'files'
$log = Join-Path $temp 'msi.log'
$arguments = '/a "{0}" /qn /norestart TARGETDIR="{1}" /L*v "{2}"' -f $msi, $extract, $log
$run = Start-Process msiexec.exe -ArgumentList $arguments -PassThru -Wait
if ($run.ExitCode -ne 0) {
    Get-Content $log -Tail 50
    throw "MSI extraction failed with exit code $($run.ExitCode)"
}
$installed = @(Get-ChildItem $extract -File -Recurse -Filter 'AwA丸子头.exe')
if ($installed.Count -ne 1) { throw 'Cannot locate the installed executable' }
foreach ($src in Get-ChildItem -LiteralPath $payload -File -Recurse) {
    $relative = [IO.Path]::GetRelativePath($payload, $src.FullName)
    $dst = Join-Path $installed[0].DirectoryName $relative
    if ((Get-FileHash -LiteralPath $src.FullName).Hash -ne (Get-FileHash -LiteralPath $dst).Hash) {
        throw "Incorrect MSI payload: $relative"
    }
}
Write-Host 'PASS extracted MSI matches the portable application'
