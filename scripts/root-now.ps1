param(
  [string]$Serial = "r86tg6ztifo75htk",
  [string]$Command = "id",
  [string]$Adb = ""
)

$ErrorActionPreference = "Stop"

if (-not $Adb) {
  $candidate = Join-Path $env:LOCALAPPDATA "Android/Sdk/platform-tools/adb.exe"
  $Adb = if (Get-Command adb -ErrorAction SilentlyContinue) { "adb" }
         elseif (Test-Path $candidate) { $candidate }
         else { throw "adb not found; pass -Adb <path-to-adb.exe>" }
}
if ([string]::IsNullOrWhiteSpace($Command)) { throw "-Command cannot be empty" }

$state = (& $Adb -s $Serial get-state) | Out-String
if ($state.Trim() -ne "device") { throw "device is not available: $($state.Trim())" }

# Quote the complete command for the device shell so every statement runs in
# the same su process. This works in Windows PowerShell 5.1 and PowerShell 7.
$escaped = $Command.Replace("'", "'\''")
$result = & $Adb -s $Serial shell "su -c '$escaped'" 2>&1 | Out-String
$exitCode = $LASTEXITCODE
Write-Host $result.TrimEnd()

if ($exitCode -eq 0 -and $result -match 'uid=0\(root\)') {
  Write-Host "[+] command completed as root"
  exit 0
}
if ($exitCode -eq 0) {
  Write-Host "[+] command completed"
  exit 0
}
Write-Host "[-] command failed (exit $exitCode); approve the Magisk prompt and retry" -ForegroundColor Yellow
exit $exitCode
