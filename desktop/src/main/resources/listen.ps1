# AI Buddy: listens once with Windows speech recognition and prints what it hears.
# Output lines: LEVEL <0-100>, PARTIAL <text>, FINAL <text>, NONE, ERROR <message>
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
function Say([string] $line) { [Console]::Out.WriteLine($line); [Console]::Out.Flush() }

try {
    Add-Type -AssemblyName System.Speech
    $installed = [System.Speech.Recognition.SpeechRecognitionEngine]::InstalledRecognizers()
    if ($installed.Count -eq 0) {
        Say "ERROR No Windows speech recognizer is installed. Add a speech language in Windows Settings, Time and language, Speech."
        exit 0
    }
    $want = if ($env:BUDDY_LANG) { $env:BUDDY_LANG } else { [Globalization.CultureInfo]::CurrentUICulture.Name }
    $info = $installed | Where-Object { $_.Culture.Name -eq $want } | Select-Object -First 1
    if (-not $info) {
        $prefix = $want.Split('-')[0]
        $info = $installed | Where-Object { $_.Culture.TwoLetterISOLanguageName -eq $prefix } | Select-Object -First 1
    }
    if (-not $info) { $info = $installed[0] }

    $engine = New-Object System.Speech.Recognition.SpeechRecognitionEngine($info)
    $engine.LoadGrammar((New-Object System.Speech.Recognition.DictationGrammar))
    $engine.SetInputToDefaultAudioDevice()
    $engine.InitialSilenceTimeout = [TimeSpan]::FromSeconds(8)
    $engine.EndSilenceTimeout = [TimeSpan]::FromMilliseconds(900)
    $engine.BabbleTimeout = [TimeSpan]::FromSeconds(20)

    Register-ObjectEvent $engine AudioLevelUpdated -SourceIdentifier level | Out-Null
    Register-ObjectEvent $engine SpeechHypothesized -SourceIdentifier partial | Out-Null
    Register-ObjectEvent $engine RecognizeCompleted -SourceIdentifier done | Out-Null

    $engine.RecognizeAsync([System.Speech.Recognition.RecognizeMode]::Single)
    Say "READY"
    $finished = $false
    while (-not $finished) {
        $e = Wait-Event -Timeout 1
        if (-not $e) { continue }
        switch ($e.SourceIdentifier) {
            "level" { Say ("LEVEL " + $e.SourceEventArgs.AudioLevel) }
            "partial" { Say ("PARTIAL " + $e.SourceEventArgs.Result.Text) }
            "done" {
                $args2 = $e.SourceEventArgs
                if ($args2.Error) { Say ("ERROR " + $args2.Error.Message) }
                elseif ($args2.Result -and $args2.Result.Text) { Say ("FINAL " + $args2.Result.Text) }
                else { Say "NONE" }
                $finished = $true
            }
        }
        Remove-Event -EventIdentifier $e.EventIdentifier
    }
    $engine.Dispose()
} catch {
    Say ("ERROR " + $_.Exception.Message)
}
