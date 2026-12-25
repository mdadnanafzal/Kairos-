# Keeps the test phone's screen on longer while developing, and puts it back afterwards.
#
#   .\scripts\dev-screen.ps1 on    -> screen timeout 10 minutes (for development)
#   .\scripts\dev-screen.ps1 off   -> back to your normal timeout (15 seconds)
#
# Why not "Stay awake" in Developer options? The phone's work profile (Microsoft Intune)
# enforces a 15-minute maximum screen timeout, and while such a policy exists Android
# ignores "Stay awake" completely. 10 minutes is inside that limit.

param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("on", "off")]
    [string]$Mode,

    # Your normal screen timeout in milliseconds (15 seconds)
    [int]$NormalTimeoutMs = 15000
)

$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$timeout = if ($Mode -eq "on") { 600000 } else { $NormalTimeoutMs }

& $adb shell settings put system screen_off_timeout $timeout
$now = & $adb shell settings get system screen_off_timeout
Write-Output "Screen timeout is now $([int]$now / 1000) seconds."
