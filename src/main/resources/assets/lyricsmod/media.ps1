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
$manager = Wait-WinRt ($managerType::RequestAsync()) $managerType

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
            $state = @{
                active      = $true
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
