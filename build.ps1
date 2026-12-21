# Compila Numbfede's Lyrics per ogni versione 26.x stabile.
# Scarica Gradle (e un JDK 25 se manca) in %LOCALAPPDATA%\LyricsModBuild.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$versions = @('26.1', '26.1.1', '26.1.2', '26.2', '26.3', '26.4', '26.4.1')
$gradleVersion = '9.8.2'

$root = $PSScriptRoot
$toolsRoot = Join-Path $env:LOCALAPPDATA 'LyricsModBuild'
$logs = Join-Path $root 'logs'
$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force -Path $toolsRoot, $logs, $dist | Out-Null
$summary = Join-Path $logs 'summary.txt'
"Numbfede's Lyrics build $(Get-Date -Format s)" | Set-Content -Encoding UTF8 $summary

function Write-Summary([string]$line) {
    Write-Host $line
    $line | Add-Content -Encoding UTF8 $summary
}

function Test-Jdk25([string]$jdkHome) {
    if (-not $jdkHome) { return $false }
    $release = Join-Path $jdkHome 'release'
    if (-not (Test-Path (Join-Path $jdkHome 'bin\javac.exe')) -or -not (Test-Path $release)) { return $false }
    return [bool](Select-String -Path $release -Pattern 'JAVA_VERSION="25' -Quiet)
}

function Find-Jdk25 {
    $candidates = New-Object System.Collections.ArrayList
    if ($env:JAVA_HOME) { [void]$candidates.Add($env:JAVA_HOME) }
    $parents = @(
        (Join-Path $env:USERPROFILE '.jdks'),
        (Join-Path $env:ProgramFiles 'Java'),
        (Join-Path $env:ProgramFiles 'Eclipse Adoptium'),
        (Join-Path $env:ProgramFiles 'Microsoft'),
        (Join-Path $env:ProgramFiles 'Zulu'),
        (Join-Path $toolsRoot 'jdk')
    )
    foreach ($parent in $parents) {
        if (Test-Path $parent) {
            Get-ChildItem -Directory $parent | ForEach-Object { [void]$candidates.Add($_.FullName) }
        }
    }
    foreach ($candidate in $candidates) {
        if (Test-Jdk25 $candidate) { return $candidate }
    }
    return $null
}

function Expand-Download([string]$url, [string]$name, [string]$targetDir) {
    $zip = Join-Path $toolsRoot $name
    Write-Host "Scarico $name..."
    Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $zip
    New-Item -ItemType Directory -Force -Path $targetDir | Out-Null
    Expand-Archive -Force -Path $zip -DestinationPath $targetDir
    Remove-Item $zip
}

try {
    $jdk = Find-Jdk25
    if (-not $jdk) {
        Expand-Download 'https://api.adoptium.net/v3/binary/latest/25/ga/windows/x64/jdk/hotspot/normal/eclipse' 'jdk25.zip' (Join-Path $toolsRoot 'jdk')
        $jdk = Find-Jdk25
    }
    if (-not $jdk) { throw 'JDK 25 non trovato e download non riuscito.' }
    $env:JAVA_HOME = $jdk
    Write-Summary "JDK: $jdk"

    $gradleHome = Join-Path $toolsRoot "gradle\gradle-$gradleVersion"
    if (-not (Test-Path (Join-Path $gradleHome 'bin\gradle.bat'))) {
        Expand-Download "https://services.gradle.org/distributions/gradle-$gradleVersion-bin.zip" 'gradle.zip' (Join-Path $toolsRoot 'gradle')
    }
    $gradle = Join-Path $gradleHome 'bin\gradle.bat'
    $projectCache = Join-Path $toolsRoot 'project-cache'

    $failed = 0
    Set-Location $root
    # I jar con il vecchio nome non vanno tenuti insieme ai nuovi.
    Get-ChildItem $dist -Filter 'lyricsmod-*.jar' -ErrorAction SilentlyContinue | Remove-Item -Force

    foreach ($mc in $versions) {
        $log = Join-Path $logs "build-$mc.log"
        Write-Host "Compilo per Minecraft $mc (la prima volta puo' richiedere diversi minuti)..."
        $command = "`"$gradle`" clean jar -Pmc=$mc --project-cache-dir `"$projectCache`" --no-daemon --console=plain --stacktrace > `"$log`" 2>&1"
        & cmd.exe /d /s /c "`"$command`""
        if ($LASTEXITCODE -eq 0) {
            $jar = Get-ChildItem (Join-Path $toolsRoot "output\$mc\libs") -Filter 'numbfedes-lyrics-*.jar' |
                Where-Object { $_.Name -notmatch 'sources' } | Select-Object -First 1
            Copy-Item -Force $jar.FullName $dist
            Write-Summary "OK    $mc -> dist\$($jar.Name)"
        } else {
            $failed++
            Write-Summary "ERRORE $mc -> logs\build-$mc.log"
        }
    }

    if ($failed -eq 0) {
        Write-Summary "Fatto: tutti i jar sono in dist\"
    } else {
        Write-Summary "Versioni non riuscite: $failed. Scrivilo a Claude: i log sono in logs\"
    }
} catch {
    Write-Summary "ERRORE build: $($_.Exception.Message)"
}
