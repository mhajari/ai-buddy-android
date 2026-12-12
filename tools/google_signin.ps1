<#
.SYNOPSIS
  One-time Google sign-in for AI Buddy (Calendar, Tasks to-do list and Gmail).

.DESCRIPTION
  Opens Google's sign-in page in your browser, gets a long-lived sign-in token, and
  sends it to AI Buddy on your watch or phone over ADB. Nothing is stored on this PC.

.EXAMPLE
  cd C:\Users\<you>\platform-tools
  powershell -ExecutionPolicy Bypass -File .\google_signin.ps1 -ClientSecretFile .\client_secret.json

  If more than one Android device is connected, add -Serial <id from "adb devices">.
  Add -NoGmail to skip Gmail access.
#>
param(
    [Parameter(Mandatory = $true)] [string] $ClientSecretFile,
    [string] $Adb = ".\adb.exe",
    [string] $Serial = "",
    [switch] $NoGmail
)

$ErrorActionPreference = "Stop"

function To-Base64Url([byte[]] $bytes) {
    [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
}

# 1. Read the OAuth client downloaded from Google Cloud (type: Desktop app)
$json = Get-Content -Raw -Path $ClientSecretFile | ConvertFrom-Json
$client = if ($json.installed) { $json.installed } else { $json.web }
if (-not $client.client_id) { throw "This file has no client_id. Download the JSON of a 'Desktop app' OAuth client." }

$scopes = @(
    "https://www.googleapis.com/auth/calendar.events",
    "https://www.googleapis.com/auth/tasks"
)
if (-not $NoGmail) { $scopes += "https://www.googleapis.com/auth/gmail.readonly" }

# 2. PKCE secret for this sign-in
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$buf = New-Object byte[] 32; $rng.GetBytes($buf)
$verifier = To-Base64Url $buf
$sha = [System.Security.Cryptography.SHA256]::Create()
$challenge = To-Base64Url ($sha.ComputeHash([Text.Encoding]::ASCII.GetBytes($verifier)))

# 3. Local listener that receives Google's answer
$listener = New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Loopback, 0)
$listener.Start()
$port = $listener.LocalEndpoint.Port
$redirect = "http://127.0.0.1:$port"

$authUrl = "https://accounts.google.com/o/oauth2/v2/auth" +
    "?client_id=" + [Uri]::EscapeDataString($client.client_id) +
    "&redirect_uri=" + [Uri]::EscapeDataString($redirect) +
    "&response_type=code" +
    "&scope=" + [Uri]::EscapeDataString($scopes -join " ") +
    "&access_type=offline&prompt=consent" +
    "&code_challenge=$challenge&code_challenge_method=S256"

Write-Host "Opening Google sign-in in your browser..."
Start-Process $authUrl

# 4. Wait for the browser to come back with a code
$code = $null
while (-not $code) {
    $conn = $listener.AcceptTcpClient()
    $stream = $conn.GetStream()
    $reader = New-Object System.IO.StreamReader($stream)
    $requestLine = $reader.ReadLine()
    $query = ""
    if ($requestLine -match '^GET\s+/\?([^ ]*)') { $query = $Matches[1] }
    $params = @{}
    foreach ($pair in $query.Split('&')) {
        if ($pair -match '^([^=]+)=(.*)$') { $params[$Matches[1]] = [Uri]::UnescapeDataString($Matches[2]) }
    }
    if ($params.ContainsKey("code")) { $code = $params["code"]; $msg = "AI Buddy is connected to Google. You can close this tab." }
    elseif ($params.ContainsKey("error")) { $msg = "Google sign-in failed: " + $params["error"] }
    else { $msg = "" }
    $html = "<html><body style='font-family:sans-serif;font-size:20px;padding:40px'>$msg</body></html>"
    $bytes = [Text.Encoding]::UTF8.GetBytes("HTTP/1.1 200 OK`r`nContent-Type: text/html; charset=utf-8`r`nContent-Length: $([Text.Encoding]::UTF8.GetByteCount($html))`r`nConnection: close`r`n`r`n$html")
    $stream.Write($bytes, 0, $bytes.Length)
    $conn.Close()
    if ($params.ContainsKey("error")) { $listener.Stop(); throw "Google sign-in failed: $($params['error'])" }
}
$listener.Stop()

# 5. Exchange the code for a long-lived refresh token
$token = Invoke-RestMethod -Method Post -Uri "https://oauth2.googleapis.com/token" -Body @{
    code          = $code
    client_id     = $client.client_id
    client_secret = $client.client_secret
    redirect_uri  = $redirect
    grant_type    = "authorization_code"
    code_verifier = $verifier
}
if (-not $token.refresh_token) { throw "Google didn't return a refresh token. Remove AI Buddy at myaccount.google.com/permissions and run this again." }

# 6. Send it to AI Buddy on the device
$adbArgs = @()
if ($Serial) { $adbArgs += @("-s", $Serial) }
$adbArgs += @(
    "shell", "am", "start", "-n", "com.aibuddy.assistant/com.aibuddy.assistant.KeySetupActivity",
    "--es", "google_client_id", $client.client_id,
    "--es", "google_client_secret", $client.client_secret,
    "--es", "google_refresh_token", $token.refresh_token
)
& $Adb @adbArgs
if ($LASTEXITCODE -ne 0) { throw "adb failed. Is the watch connected? Run '$Adb devices' and try again (add -Serial if there are several)." }

Write-Host ""
Write-Host "Done! Check the watch: it should say 'Google connected!'." -ForegroundColor Green
Write-Host "Try: 'add dentist tomorrow at 3pm' or 'add buy milk to my to-do list'."
