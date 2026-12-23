# Installs the app and opens it as its owner would, takes a picture of the screen, removes the app again, and fails if it has
# closed by itself, unpacked something into the temporary folder, or taken the owner's things with it.
$ErrorActionPreference = 'Stop'
$out = 'desktop/build/opened'
New-Item -ItemType Directory -Force $out | Out-Null
$installer = (Resolve-Path 'desktop/build/compose/binaries/main/exe/*.exe').Path
$installing = Start-Process $installer -ArgumentList '/qn' -PassThru -Wait
if ($installing.ExitCode -ne 0) { throw "The installer ended with $($installing.ExitCode)" }
$app = "$env:LOCALAPPDATA/Jarvis/Jarvis.exe"
$data = "$env:LOCALAPPDATA/Jarvis Data"
$running = Start-Process $app -PassThru -RedirectStandardError "$out/errors.txt" -RedirectStandardOutput "$out/output.txt"
Start-Sleep 25
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
$screen = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
$picture = New-Object System.Drawing.Bitmap $screen.Width, $screen.Height
[System.Drawing.Graphics]::FromImage($picture).CopyFromScreen($screen.Location, [System.Drawing.Point]::Empty, $screen.Size)
$picture.Save("$PWD/$out/screen.png")
Copy-Item "$data/problems.txt" $out -ErrorAction SilentlyContinue
Get-Content "$out/problems.txt", "$out/errors.txt" -ErrorAction SilentlyContinue | Select-Object -First 60
if ($running.HasExited) { throw "Jarvis closed by itself with $($running.ExitCode)" }
if (-not (Select-String -Quiet 'Everything runs' "$out/problems.txt")) { throw 'Jarvis did not get to an open window' }

# Nothing of Jarvis's may be unpacked into the temporary folder, because virus scanners take that for something that hides.
$loaded = Get-Process Jarvis | ForEach-Object { $_.Modules } | Select-Object -ExpandProperty FileName -Unique
$loaded | Where-Object { $_ -match 'face|litertlm|jnidispatch|iroh|sqlite|dxil|dxcompiler|skiko' }
$unpacked = $loaded | Where-Object { $_ -match '\\Temp\\' }

# Opening it again shows the one that is open, and doesn't start a second.
$second = Start-Process $app -PassThru
if (-not $second.WaitForExit(20000)) { throw 'A second Jarvis stayed open' }
Start-Sleep 2
if (Test-Path "$data/show") { throw 'The open Jarvis did not notice that he was asked for' }

Get-Process Jarvis | Stop-Process -Force
if ($unpacked) { throw "Loaded from the temporary folder: $unpacked" }

# Each new version removes the old one first, and that must leave his models and memories alone.
Start-Sleep 2
$windows = New-Object -ComObject WindowsInstaller.Installer
$product = @($windows.GetType().InvokeMember('RelatedProducts', 'GetProperty', $null, $windows, @('{4E5C9A0E-7D0A-4C55-9D55-2F1F7F0D6A63}')))[0]
$removing = Start-Process msiexec -ArgumentList '/x', $product, '/qn' -PassThru -Wait
if ($removing.ExitCode -ne 0) { throw "Removing it ended with $($removing.ExitCode)" }
if (Test-Path $app) { throw 'The app is still there' }
if (-not (Test-Path "$data/problems.txt")) { throw 'Removing the app took the things of the owner with it' }
'Installed, opened, opened again and removed.'
