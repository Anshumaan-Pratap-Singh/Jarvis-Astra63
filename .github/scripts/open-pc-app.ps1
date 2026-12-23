# Opens the finished app as its owner would, takes a picture of the screen, and fails if the app has closed by itself.
$ErrorActionPreference = 'Stop'
$out = 'desktop/build/opened'
New-Item -ItemType Directory -Force $out | Out-Null
$app = Resolve-Path 'desktop/build/compose/binaries/main/app/Jarvis/Jarvis.exe'
$running = Start-Process $app -PassThru -RedirectStandardError "$out/errors.txt" -RedirectStandardOutput "$out/output.txt"
Start-Sleep 25
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
$screen = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
$picture = New-Object System.Drawing.Bitmap $screen.Width, $screen.Height
[System.Drawing.Graphics]::FromImage($picture).CopyFromScreen($screen.Location, [System.Drawing.Point]::Empty, $screen.Size)
$picture.Save("$PWD/$out/screen.png")
Copy-Item "$env:LOCALAPPDATA/Jarvis/problems.txt" $out -ErrorAction SilentlyContinue
Get-Content "$out/problems.txt", "$out/errors.txt" -ErrorAction SilentlyContinue | Select-Object -First 60
if ($running.HasExited) { throw "Jarvis closed by itself with $($running.ExitCode)" }
# Nothing of Jarvis's may be unpacked into the temporary folder, because virus scanners take that for something that hides.
$loaded = Get-Process Jarvis | ForEach-Object { $_.Modules } | Select-Object -ExpandProperty FileName -Unique
$loaded | Where-Object { $_ -match 'face|litertlm|jnidispatch|iroh|sqlite|dxil|dxcompiler|skiko' }
$unpacked = $loaded | Where-Object { $_ -match '\\Temp\\' }
Stop-Process -Id $running.Id -Force
if ($unpacked) { throw "Loaded from the temporary folder: $unpacked" }
