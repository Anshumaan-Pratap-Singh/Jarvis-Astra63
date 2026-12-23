# Lets Microsoft Defender look at the finished app and its installer, with today's signatures. Fails if it names a threat, or if
# it doesn't notice the harmless file that every scanner should (EICAR's), because then its silence would mean nothing.
$ErrorActionPreference = 'Stop'
$defender = Get-ChildItem "$env:ProgramData/Microsoft/Windows Defender/Platform/*/MpCmdRun.exe", "$env:ProgramFiles/Windows Defender/MpCmdRun.exe" -ErrorAction SilentlyContinue |
    Select-Object -First 1
if (-not $defender) { throw 'There is no Defender on this machine' }
Set-Service WinDefend -StartupType Automatic -ErrorAction SilentlyContinue
Start-Service WinDefend -ErrorAction SilentlyContinue
& $defender.FullName -SignatureUpdate | Select-Object -Last 2
# GitHub tells Defender to leave whole drives alone, which is no use here.
$left = (Get-MpPreference).ExclusionPath
if ($left) { Remove-MpPreference -ExclusionPath $left }
Get-MpComputerStatus | Select-Object AMRunningMode, AntivirusSignatureVersion, AntivirusSignatureLastUpdated | Format-List

# With -DisableRemediation it removes nothing. 0 is clean, 2 is a threat.
function Find-Threat($path) {
    & $defender.FullName -Scan -ScanType 3 -File $path -DisableRemediation | Out-Host
    $LASTEXITCODE
}

$known = "$env:RUNNER_TEMP/eicar.txt"
[IO.File]::WriteAllText($known, 'X5O!P%@AP[4\PZX54(P^)7CC)7}$' + 'EICAR-STANDARD-ANTIVIRUS-TEST-FILE' + '!$H+H*')
if ((Find-Threat $known) -ne 2) { throw 'Defender misses the test file, so it says nothing about Jarvis' }

$installer = (Resolve-Path 'desktop/build/compose/binaries/main/exe/*.exe').Path
Get-FileHash $installer | Format-List
foreach ($path in $installer, (Resolve-Path 'desktop/build/compose/binaries/main/app/Jarvis').Path) {
    if ((Find-Threat $path) -ne 0) { throw "Defender doesn't call this clean: $path" }
}
'Defender found nothing in Jarvis.'
exit 0
