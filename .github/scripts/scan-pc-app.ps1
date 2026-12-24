# Lets Microsoft Defender look at the finished app and its installer, with today's signatures. Fails if it names a threat, or if
# it doesn't notice the harmless file that every scanner should (EICAR's), because then its silence would mean nothing.
$ErrorActionPreference = 'Stop'
$defender = Get-ChildItem "$env:ProgramData/Microsoft/Windows Defender/Platform/*/MpCmdRun.exe", "$env:ProgramFiles/Windows Defender/MpCmdRun.exe" -ErrorAction SilentlyContinue |
    Select-Object -First 1
if (-not $defender) { throw 'There is no Defender on this machine' }
Set-Service WinDefend -StartupType Automatic -ErrorAction SilentlyContinue
# Its service is off on some of GitHub's machines, and takes a while to answer after it starts.
$until = (Get-Date).AddMinutes(3)
while ($true) {
    Start-Service WinDefend -ErrorAction SilentlyContinue -ErrorVariable refused
    try { $null = Get-MpPreference -ErrorAction Stop; break } catch {
        "Defender doesn't answer yet: $_ $refused (service: $((Get-Service WinDefend -ErrorAction SilentlyContinue).Status))"
        if ((Get-Date) -gt $until) { throw }
        Start-Sleep 10
    }
}
& $defender.FullName -SignatureUpdate | Select-Object -Last 2
# GitHub's machines tell Defender to leave whole drives and packed files alone, which is no use here.
(Get-MpPreference).ExclusionPath | Where-Object { $_ } | ForEach-Object { Remove-MpPreference -ExclusionPath $_ }
Set-MpPreference -DisableArchiveScanning $false -PUAProtection Enabled
Get-MpPreference | Select-Object ExclusionPath, DisableArchiveScanning, PUAProtection | Format-List
Get-MpComputerStatus | Select-Object AMRunningMode, AntivirusSignatureVersion, AntivirusSignatureLastUpdated | Format-List

# With -DisableRemediation it removes nothing. 0 is clean, 2 is a threat or a scan that Defender gave up.
function Find-Threat($path) {
    $script:said = & $defender.FullName -Scan -ScanType 3 -File $path -DisableRemediation 2>&1 | Out-String
    $script:said | Out-Host
    $LASTEXITCODE
}

$known = Join-Path $env:RUNNER_TEMP 'eicar.txt' # With a "/" in it Defender skips the file.
[IO.File]::WriteAllText($known, 'X5O!P%@AP[4\PZX54(P^)7CC)7}$' + 'EICAR-STANDARD-ANTIVIRUS-TEST-FILE' + '!$H+H*')
$until = (Get-Date).AddMinutes(2) # Defender takes a moment to follow new settings.
while (($found = Find-Threat $known) -ne 2 -and (Get-Date) -lt $until) { Start-Sleep 10 }
if ($found -ne 2) { throw 'Defender misses the test file, so it says nothing about Jarvis' }

$installer = (Resolve-Path 'desktop/build/compose/binaries/main/exe/*.exe').Path
Get-FileHash $installer | Format-List
foreach ($path in $installer, (Resolve-Path 'desktop/build/compose/binaries/main/app/Jarvis').Path) {
    # Defender gives up when it starts anew after an update. Then it has to look again, because only a finished scan counts.
    $until = (Get-Date).AddMinutes(5)
    while ((Find-Threat $path) -ne 0) {
        if ($said -notmatch 'Failed with hr' -or (Get-Date) -gt $until) { throw "Defender doesn't call this clean: $path" }
        Start-Sleep 20
    }
}
'Defender found nothing in Jarvis.'
exit 0
