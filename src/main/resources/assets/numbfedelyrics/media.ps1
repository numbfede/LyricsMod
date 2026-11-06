# Legge la canzone in riproduzione dai controlli multimediali di Windows
# e scrive una riga JSON ogni 500 ms. Solo lettura: non controlla i player.
param([int]$ParentPid = 0, [int]$Count = 0)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)

Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTaskGeneric = [System.WindowsRuntimeSystemExtensions].GetMethods() |
    Where-Object { $_.Name -eq 'AsTask' -and $_.IsGenericMethodDefinition -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } |
    Select-Object -First 1

function Wait-WinRt($operation, [Type]$resultType) {
    $task = $asTaskGeneric.MakeGenericMethod($resultType).Invoke($null, @($operation))
    [void]$task.Wait(5000)
    return $task.Result
}

$managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$propertiesType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType = WindowsRuntime]
$streamType = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
$manager = Wait-WinRt ($managerType::RequestAsync()) $managerType

# Copertina: salvata accanto allo script quando cambia brano. Alcuni player la aggiornano
# un attimo dopo il titolo, quindi si riprova dopo qualche secondo. Solo se avviato dalla mod:
# il test dalla cartella del progetto non deve scrivere file tra i sorgenti.
$saveCovers = $ParentPid -gt 0
$coverFile = Join-Path $PSScriptRoot 'cover.img'
$coverTemp = Join-Path $PSScriptRoot 'cover.tmp'
$coverId = 0
$coverKey = ''
$coverAttempts = 0
$coverNextMs = 0

function Save-Cover($properties) {
    if ($null -eq $properties.Thumbnail) { return $false }
    $random = Wait-WinRt ($properties.Thumbnail.OpenReadAsync()) $streamType
    if ($null -eq $random) { return $false }
    $source = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($random)
    $target = [System.IO.File]::Create($coverTemp)
    try { $source.CopyTo($target) } finally { $target.Dispose(); $source.Dispose() }
    if ((Get-Item -LiteralPath $coverTemp).Length -lt 64) { return $false }
    Move-Item -LiteralPath $coverTemp -Destination $coverFile -Force
    return $true
}

$written = 0
while ($true) {
    if ($ParentPid -gt 0 -and -not (Get-Process -Id $ParentPid -ErrorAction SilentlyContinue)) { exit 0 }

    $state = @{ active = $false }
    try {
        $session = $manager.GetCurrentSession()
        if ($null -ne $session) {
            $properties = Wait-WinRt ($session.TryGetMediaPropertiesAsync()) $propertiesType
            $timeline = $session.GetTimelineProperties()
            $playback = $session.GetPlaybackInfo()
            $key = [string]$properties.Title + "`n" + [string]$properties.Artist
            $now = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
            if ($key -ne $coverKey) {
                $coverKey = $key
                $coverAttempts = 0
                $coverNextMs = $now
            }
            if ($saveCovers -and $coverAttempts -lt 3 -and $now -ge $coverNextMs) {
                $coverAttempts++
                $coverNextMs = $now + 2500
                try {
                    if (Save-Cover $properties) { $coverId++ }
                } catch { }
            }
            $state = @{
                active      = $true
                coverId     = $coverId
                hasCover    = ($null -ne $properties.Thumbnail)
                app         = [string]$session.SourceAppUserModelId
                title       = [string]$properties.Title
                artist      = [string]$properties.Artist
                album       = [string]$properties.AlbumTitle
                playing     = ($playback.PlaybackStatus.ToString() -eq 'Playing')
                positionMs  = [long]$timeline.Position.TotalMilliseconds
                durationMs  = [long]$timeline.EndTime.TotalMilliseconds
                updatedAtMs = [long]$timeline.LastUpdatedTime.ToUnixTimeMilliseconds()
                nowMs       = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
            }
        }
    } catch {
        $state = @{ active = $false; error = $_.Exception.Message }
    }

    [Console]::Out.WriteLine(($state | ConvertTo-Json -Compress))
    [Console]::Out.Flush()

    $written++
    if ($Count -gt 0 -and $written -ge $Count) { exit 0 }
    Start-Sleep -Milliseconds 500
}
