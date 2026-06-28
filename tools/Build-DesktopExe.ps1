param(
    [string]$JavaHome = '',
    [string]$WixBin = 'C:\Program Files (x86)\WiX Toolset v3.14\bin',
    [ValidateSet('exe', 'app-image', 'both')][string]$Type = 'app-image',
    [string]$TestsJson = '',
    [string]$AppVersion = '1.0.24',
    [string]$AppName = 'TerminalResource',
    [string]$DisplayName = '',
    [string]$BetaLabel = 'beta'
)

$ErrorActionPreference = 'Stop'

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$DesktopRoot = Join-Path $ProjectRoot 'desktop'
$SrcRoot = Join-Path $DesktopRoot 'src\main\java'
$ResRoot = Join-Path $DesktopRoot 'src\main\resources'
$BuildRoot = Join-Path $ProjectRoot 'build\desktop'
$ClassesDir = Join-Path $BuildRoot 'classes'
$JarPath = Join-Path $BuildRoot 'jar\TestRoadDesktop.jar'
$InstallerDir = Join-Path $ProjectRoot 'build\desktop-installer'
$PortableDir = Join-Path $ProjectRoot 'build\desktop-portable'

if ([string]::IsNullOrWhiteSpace($JavaHome)) {
    $BundledJava = Join-Path $ProjectRoot '.toolchain\jdk\jdk-17.0.18+8'
    if (Test-Path -LiteralPath $BundledJava) {
        $JavaHome = $BundledJava
    } elseif ($env:JAVA_HOME) {
        $JavaHome = $env:JAVA_HOME
    } else {
        throw 'JDK not found: pass -JavaHome or set JAVA_HOME.'
    }
}

if ([string]::IsNullOrWhiteSpace($TestsJson)) {
    $TestsJson = Join-Path $ProjectRoot 'app\src\main\assets\tests.json'
}
if ([string]::IsNullOrWhiteSpace($DisplayName)) {
    $DisplayName = $AppName
}

$TestsJson = (Resolve-Path -LiteralPath $TestsJson).Path
$BetaName = "$AppName-$AppVersion-$BetaLabel"

$Javac = Join-Path $JavaHome 'bin\javac.exe'
$Jar = Join-Path $JavaHome 'bin\jar.exe'
$JPackage = Join-Path $JavaHome 'bin\jpackage.exe'

$RequiredTools = @($Javac, $Jar, $JPackage, $TestsJson)
if ($Type -eq 'exe' -or $Type -eq 'both') {
    $RequiredTools += (Join-Path $WixBin 'candle.exe')
    $RequiredTools += (Join-Path $WixBin 'light.exe')
}

foreach ($tool in $RequiredTools) {
    if (!(Test-Path -LiteralPath $tool)) {
        throw "Not found: $tool"
    }
}

$env:JAVA_HOME = $JavaHome
$env:PATH = (Join-Path $JavaHome 'bin') + [IO.Path]::PathSeparator + $WixBin + [IO.Path]::PathSeparator + $env:PATH

function Invoke-Checked {
    param(
        [Parameter(Mandatory=$true)][string]$File,
        [Parameter(Mandatory=$true)][string[]]$Arguments
    )
    & $File @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "Command failed with exit code $LASTEXITCODE`: $File $($Arguments -join ' ')"
    }
}

if (Test-Path -LiteralPath $BuildRoot) {
    Remove-Item -LiteralPath $BuildRoot -Recurse -Force
}
if (($Type -eq 'exe' -or $Type -eq 'both') -and (Test-Path -LiteralPath $InstallerDir)) {
    Remove-Item -LiteralPath $InstallerDir -Recurse -Force
}

New-Item -ItemType Directory -Force -Path $ClassesDir, (Split-Path -Parent $JarPath) | Out-Null
if ($Type -eq 'exe' -or $Type -eq 'both') {
    New-Item -ItemType Directory -Force -Path $InstallerDir | Out-Null
}
if ($Type -eq 'app-image' -or $Type -eq 'both') {
    New-Item -ItemType Directory -Force -Path $PortableDir | Out-Null
}

$Sources = Get-ChildItem -Path $SrcRoot -Filter '*.java' -Recurse | ForEach-Object { $_.FullName }
Invoke-Checked $Javac (@('-encoding', 'UTF-8', '-d', $ClassesDir) + $Sources)

Copy-Item -Path (Join-Path $ResRoot '*') -Destination $ClassesDir -Recurse -Force
Copy-Item -LiteralPath $TestsJson -Destination (Join-Path $ClassesDir 'tests.json') -Force
Invoke-Checked $Jar @('--create', '--file', $JarPath, '--main-class', 'com.testroad.desktop.TestRoadDesktop', '-C', $ClassesDir, '.')

$CommonPackageArgs = @(
    '--name', $AppName,
    '--app-version', $AppVersion,
    '--vendor', 'testroad',
    '--input', (Split-Path -Parent $JarPath),
    '--main-jar', (Split-Path -Leaf $JarPath),
    '--main-class', 'com.testroad.desktop.TestRoadDesktop',
    '--java-options', "-Dtestroad.appName=$DisplayName",
    '--verbose'
)

if ($Type -eq 'exe' -or $Type -eq 'both') {
    Invoke-Checked $JPackage (@('--type', 'exe') + $CommonPackageArgs + @(
        '--dest', $InstallerDir,
        '--win-menu',
        '--win-shortcut',
        '--win-dir-chooser'
    ))
    $Installer = Get-ChildItem -LiteralPath $InstallerDir -Filter '*.exe' | Select-Object -First 1
    if ($Installer) {
        $VersionedInstaller = Join-Path $InstallerDir "$BetaName.exe"
        Copy-Item -LiteralPath $Installer.FullName -Destination $VersionedInstaller -Force
    }
    Get-ChildItem -LiteralPath $InstallerDir -Filter '*.exe' | Select-Object FullName, Length, LastWriteTime
}

if ($Type -eq 'app-image' -or $Type -eq 'both') {
    $BasePortableDir = Join-Path $PortableDir $AppName
    $VersionedPortableDir = Join-Path $PortableDir $BetaName
    foreach ($dir in @($BasePortableDir, $VersionedPortableDir)) {
        if (Test-Path -LiteralPath $dir) {
            Remove-Item -LiteralPath $dir -Recurse -Force
        }
    }

    Invoke-Checked $JPackage (@('--type', 'app-image') + $CommonPackageArgs + @('--dest', $PortableDir))

    Copy-Item -LiteralPath $BasePortableDir -Destination $VersionedPortableDir -Recurse -Force
    Get-Item -LiteralPath (Join-Path $BasePortableDir "$AppName.exe"), (Join-Path $VersionedPortableDir "$AppName.exe") |
        Select-Object FullName, Length, LastWriteTime
}
