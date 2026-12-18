# Packs the app folder that :app:createDistributable builds into an unsigned MSIX for one
# processor. The Compose plugin has no MSIX target, so this adds the manifest and logos MSIX needs
# and runs the Windows SDK's makeappx. The Store signs what it publishes; any other install needs
# the package signed first.
param(
  [Parameter(Mandatory)] [ValidateSet('x64', 'arm64')] [string] $Arch,
  [Parameter(Mandatory)] [string] $Version,
  [Parameter(Mandatory)] [string] $IdentityName,
  [Parameter(Mandatory)] [string] $Publisher,
  [Parameter(Mandatory)] [string] $Out
)
$ErrorActionPreference = 'Stop'

$root = Split-Path $PSScriptRoot
$app = Join-Path $root 'app/build/compose/binaries/main/app/GrainCraft Studio'
if (-not (Test-Path $app)) { throw "No app folder at $app; run :app:createDistributable first" }

$stage = Join-Path $root 'app/build/msix/stage'
Remove-Item $stage -Recurse -Force -ErrorAction SilentlyContinue
Copy-Item $app $stage -Recurse

# The logos are the window icon scaled to the sizes the manifest names.
Add-Type -AssemblyName System.Drawing
$icon = [Drawing.Image]::FromFile(
  (Join-Path $root 'app/src/commonMain/composeResources/drawable/graincraft_studio.png'))
New-Item (Join-Path $stage 'Assets') -ItemType Directory | Out-Null
foreach ($logo in @(@('StoreLogo', 50), @('Square44x44Logo', 44), @('Square150x150Logo', 150))) {
  $size = $logo[1]
  $bitmap = New-Object Drawing.Bitmap $size, $size
  $g = [Drawing.Graphics]::FromImage($bitmap)
  $g.InterpolationMode = [Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
  $g.DrawImage($icon, 0, 0, $size, $size)
  $g.Dispose()
  $bitmap.Save((Join-Path $stage "Assets/$($logo[0]).png"), [Drawing.Imaging.ImageFormat]::Png)
  $bitmap.Dispose()
}
$icon.Dispose()

# MSIX versions have four parts.
$parts = @($Version.Split('.'))
while ($parts.Count -lt 4) { $parts += '0' }
$msixVersion = $parts -join '.'

@"
<?xml version="1.0" encoding="utf-8"?>
<Package
  xmlns="http://schemas.microsoft.com/appx/manifest/foundation/windows10"
  xmlns:uap="http://schemas.microsoft.com/appx/manifest/uap/windows10"
  xmlns:rescap="http://schemas.microsoft.com/appx/manifest/foundation/windows10/restrictedcapabilities"
  IgnorableNamespaces="uap rescap">
  <Identity Name="$IdentityName" Publisher="$Publisher" Version="$msixVersion"
    ProcessorArchitecture="$Arch" />
  <Properties>
    <DisplayName>GrainCraft Studio</DisplayName>
    <PublisherDisplayName>Jay R. Gindin</PublisherDisplayName>
    <Logo>Assets\StoreLogo.png</Logo>
  </Properties>
  <Dependencies>
    <TargetDeviceFamily Name="Windows.Desktop" MinVersion="10.0.17763.0"
      MaxVersionTested="10.0.26100.0" />
  </Dependencies>
  <Resources>
    <Resource Language="en-us" />
  </Resources>
  <Applications>
    <Application Id="App" Executable="GrainCraft Studio.exe"
      EntryPoint="Windows.FullTrustApplication">
      <uap:VisualElements DisplayName="GrainCraft Studio"
        Description="Design end-grain and edge-grain cutting boards and print a shop packet."
        BackgroundColor="transparent" Square150x150Logo="Assets\Square150x150Logo.png"
        Square44x44Logo="Assets\Square44x44Logo.png" />
    </Application>
  </Applications>
  <Capabilities>
    <rescap:Capability Name="runFullTrust" />
  </Capabilities>
</Package>
"@ | Set-Content (Join-Path $stage 'AppxManifest.xml') -Encoding utf8

# The SDK's newest makeappx, for this processor where the SDK has one.
$hostArch = if ($env:PROCESSOR_ARCHITECTURE -eq 'ARM64') { 'arm64' } else { 'x64' }
$tools = Get-ChildItem "${env:ProgramFiles(x86)}\Windows Kits\10\bin\*\*\makeappx.exe" |
  Sort-Object { [version]$_.Directory.Parent.Name } -Descending
$makeappx = ($tools | Where-Object { $_.Directory.Name -eq $hostArch } | Select-Object -First 1)
if (-not $makeappx) { $makeappx = $tools | Where-Object { $_.Directory.Name -eq 'x64' } | Select-Object -First 1 }
if (-not $makeappx) { throw 'makeappx.exe was not found in the Windows SDK' }
Write-Output "makeappx: $($makeappx.FullName)"

New-Item (Split-Path $Out) -ItemType Directory -Force | Out-Null
& $makeappx.FullName pack /d $stage /p $Out /o
if ($LASTEXITCODE -ne 0) { throw "makeappx failed with $LASTEXITCODE" }
Write-Output "Packed $Out"
