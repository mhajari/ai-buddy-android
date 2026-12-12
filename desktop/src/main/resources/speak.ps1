# AI Buddy: speaks the text in $env:BUDDY_TEXT with Windows text-to-speech.
$ErrorActionPreference = "Stop"
try {
    Add-Type -AssemblyName System.Speech
    $synth = New-Object System.Speech.Synthesis.SpeechSynthesizer
    $synth.SetOutputToDefaultAudioDevice()
    if ($env:BUDDY_LANG) {
        try {
            $culture = [Globalization.CultureInfo]::GetCultureInfo($env:BUDDY_LANG)
            $voice = $synth.GetInstalledVoices($culture) | Where-Object { $_.Enabled } | Select-Object -First 1
            if ($voice) { $synth.SelectVoice($voice.VoiceInfo.Name) }
        } catch { }
    }
    $synth.Rate = 1
    $synth.Speak($env:BUDDY_TEXT)
    $synth.Dispose()
} catch {
    [Console]::Error.WriteLine($_.Exception.Message)
    exit 1
}
