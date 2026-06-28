param(
    [string]$AndroidSdk = "$env:LOCALAPPDATA\Android\Sdk",
    [string]$JavaHome = 'C:\Program Files\Android\Android Studio\jbr',
    [string]$OutApk = 'C:\Users\t11mson\Desktop\testy\TestRoadApp\build\outputs\TerminalResource.apk'
)

$ErrorActionPreference = 'Stop'

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$AppRoot = Join-Path $ProjectRoot 'app\src\main'
$BuildRoot = Join-Path $ProjectRoot 'build\manual'
$CompiledRes = Join-Path $BuildRoot 'compiled-res.zip'
$LinkedApk = Join-Path $BuildRoot 'linked.apk'
$UnsignedApk = Join-Path $BuildRoot 'unsigned.apk'
$AlignedApk = Join-Path $BuildRoot 'aligned.apk'
$ClassesDir = Join-Path $BuildRoot 'classes'
$ClassesJar = Join-Path $BuildRoot 'classes.jar'
$DexDir = Join-Path $BuildRoot 'dex'
$GenDir = Join-Path $BuildRoot 'gen'
$KeyStore = Join-Path $ProjectRoot 'build\testroad-debug.jks'

$BuildTools = Join-Path $AndroidSdk 'build-tools\36.1.0'
$PlatformJar = Join-Path $AndroidSdk 'platforms\android-36\android.jar'
if (!(Test-Path -LiteralPath $PlatformJar)) {
    $PlatformJar = Join-Path $AndroidSdk 'platforms\android-36.1\android.jar'
}
$Aapt2 = Join-Path $BuildTools 'aapt2.exe'
$D8 = Join-Path $BuildTools 'd8.bat'
$ZipAlign = Join-Path $BuildTools 'zipalign.exe'
$ApkSigner = Join-Path $BuildTools 'apksigner.bat'
$Javac = Join-Path $JavaHome 'bin\javac.exe'
$Jar = Join-Path $JavaHome 'bin\jar.exe'
$KeyTool = Join-Path $JavaHome 'bin\keytool.exe'

$env:JAVA_HOME = $JavaHome
$env:PATH = (Join-Path $JavaHome 'bin') + [IO.Path]::PathSeparator + $env:PATH

foreach ($tool in @($Aapt2, $D8, $ZipAlign, $ApkSigner, $Javac, $Jar, $KeyTool, $PlatformJar)) {
    if (!(Test-Path -LiteralPath $tool)) {
        throw "Не найден инструмент: $tool"
    }
}

function Invoke-Checked {
    param(
        [Parameter(Mandatory=$true)][string]$File,
        [Parameter(Mandatory=$true)][string[]]$Arguments
    )
    & $File @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "Команда завершилась с ошибкой $LASTEXITCODE`: $File $($Arguments -join ' ')"
    }
}

if (Test-Path -LiteralPath $BuildRoot) {
    Remove-Item -LiteralPath $BuildRoot -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $BuildRoot, $ClassesDir, $DexDir, $GenDir, (Split-Path -Parent $OutApk) | Out-Null

Invoke-Checked $Aapt2 @('compile', '--dir', (Join-Path $AppRoot 'res'), '-o', $CompiledRes)
Invoke-Checked $Aapt2 @(
    'link',
    '-I', $PlatformJar,
    '--manifest', (Join-Path $AppRoot 'AndroidManifest.xml'),
    '--java', $GenDir,
    '--min-sdk-version', '23',
    '--target-sdk-version', '36',
    '-A', (Join-Path $AppRoot 'assets'),
    '-o', $LinkedApk,
    $CompiledRes
)

$Sources = @()
$Sources += Get-ChildItem -Path (Join-Path $AppRoot 'java') -Filter '*.java' -Recurse | ForEach-Object { $_.FullName }
$Sources += Get-ChildItem -Path $GenDir -Filter '*.java' -Recurse | ForEach-Object { $_.FullName }

Invoke-Checked $Javac (@('-encoding', 'UTF-8', '-source', '8', '-target', '8', '-classpath', $PlatformJar, '-d', $ClassesDir) + $Sources)
Invoke-Checked $Jar @('cf', $ClassesJar, '-C', $ClassesDir, '.')
Invoke-Checked $D8 @('--min-api', '23', '--lib', $PlatformJar, '--output', $DexDir, $ClassesJar)

Copy-Item -LiteralPath $LinkedApk -Destination $UnsignedApk -Force
$UnsignedZip = [IO.Path]::ChangeExtension($UnsignedApk, '.zip')
if (Test-Path -LiteralPath $UnsignedZip) {
    Remove-Item -LiteralPath $UnsignedZip -Force
}
Copy-Item -LiteralPath $UnsignedApk -Destination $UnsignedZip -Force
Compress-Archive -Path (Join-Path $DexDir 'classes.dex') -DestinationPath $UnsignedZip -Update
Move-Item -LiteralPath $UnsignedZip -Destination $UnsignedApk -Force

Invoke-Checked $ZipAlign @('-f', '-p', '4', $UnsignedApk, $AlignedApk)

if (!(Test-Path -LiteralPath $KeyStore)) {
    Invoke-Checked $KeyTool @(
        '-genkeypair',
        '-keystore', $KeyStore,
        '-storepass', 'android',
        '-keypass', 'android',
        '-alias', 'androiddebugkey',
        '-keyalg', 'RSA',
        '-keysize', '2048',
        '-validity', '10000',
        '-dname', 'CN=Android Debug,O=Android,C=US'
    )
}

Invoke-Checked $ApkSigner @(
    'sign',
    '--ks', $KeyStore,
    '--ks-pass', 'pass:android',
    '--key-pass', 'pass:android',
    '--out', $OutApk,
    $AlignedApk
)

Invoke-Checked $ApkSigner @('verify', '--verbose', '--print-certs', $OutApk)
Write-Output "APK готов: $OutApk"

$ManifestText = Get-Content -LiteralPath (Join-Path $AppRoot 'AndroidManifest.xml') -Raw
$VersionName = 'beta'
if ($ManifestText -match 'android:versionName="([^"]+)"') {
    $VersionName = $Matches[1]
}
$VersionedApk = Join-Path (Split-Path -Parent $OutApk) ("TerminalResource-$VersionName.apk")
Copy-Item -LiteralPath $OutApk -Destination $VersionedApk -Force
Write-Output "Версионная beta-копия: $VersionedApk"
