# Adds an "Open GrainCraft Studio" checkbox, ticked, to the Finish page of the MSI that jpackage
# builds, and makes Finish start the installed app when it is ticked. jpackage has no option for
# this, but its Finish page is WiX's ExitDialog, which already carries a checkbox that shows only
# when WIXUI_EXITDIALOGOPTIONALCHECKBOXTEXT is set and the product was not installed before. This
# sets that text, ticks the box, and adds the action and the Finish event that runs it. The MSI is
# edited in place, and read back before it is written so a table jpackage lays out differently fails the build here.
param([Parameter(Mandatory)][string]$Msi)

$ErrorActionPreference = 'Stop'

$installer = New-Object -ComObject WindowsInstaller.Installer

function Invoke-Com($target, [string]$member, [string]$kind, [object[]]$arguments = $null) {
  $flags = [Reflection.BindingFlags]$kind
  $target.GetType().InvokeMember($member, $flags, $null, $target, $arguments)
}

function Get-Rows($db, [string]$sql, [int]$columns) {
  $view = Invoke-Com $db 'OpenView' 'InvokeMethod' @($sql)
  Invoke-Com $view 'Execute' 'InvokeMethod' | Out-Null
  # Each row is an object with its columns in C, so a one-row result is not unrolled into its
  # columns by the pipeline.
  while ($record = Invoke-Com $view 'Fetch' 'InvokeMethod') {
    [pscustomobject]@{
      C = @(1..$columns | ForEach-Object { Invoke-Com $record 'StringData' 'GetProperty' @([int]$_) })
    }
  }
  Invoke-Com $view 'Close' 'InvokeMethod' | Out-Null
}

function Invoke-Sql($db, [string]$sql) {
  $view = Invoke-Com $db 'OpenView' 'InvokeMethod' @($sql)
  Invoke-Com $view 'Execute' 'InvokeMethod' | Out-Null
  Invoke-Com $view 'Close' 'InvokeMethod' | Out-Null
}

# 1 is msiOpenDatabaseModeTransact: changes are written only by Commit.
$path = (Resolve-Path $Msi).Path
$db = Invoke-Com $installer 'OpenDatabase' 'InvokeMethod' @($path, 1)

$exe = @(Get-Rows $db 'SELECT `File`, `FileName` FROM `File`' 2 |
  Where-Object { $_.C[1] -match '(^|\|)GrainCraft Studio\.exe$' })
if ($exe.Count -ne 1) { throw "Expected one GrainCraft Studio.exe in the File table" }
$fileKey = $exe[0].C[0]

$checkbox = Get-Rows $db 'SELECT `Control` FROM `Control` WHERE `Dialog_` = ''ExitDialog''' 1 |
  Where-Object { $_.C[0] -eq 'OptionalCheckBox' }
if (-not $checkbox) { throw 'The Finish page (ExitDialog) has no OptionalCheckBox' }

Invoke-Sql $db ("INSERT INTO ``Property`` (``Property``, ``Value``) " +
  "VALUES ('WIXUI_EXITDIALOGOPTIONALCHECKBOXTEXT', 'Open GrainCraft Studio')")
Invoke-Sql $db ("INSERT INTO ``Property`` (``Property``, ``Value``) " +
  "VALUES ('WIXUI_EXITDIALOGOPTIONALCHECKBOX', '1')")

# A checkbox sets its property to its CheckBox table value when ticked, and clears it when not.
$known = Get-Rows $db 'SELECT `Property` FROM `CheckBox`' 1 |
  Where-Object { $_.C[0] -eq 'WIXUI_EXITDIALOGOPTIONALCHECKBOX' }
if (-not $known) {
  Invoke-Sql $db ("INSERT INTO ``CheckBox`` (``Property``, ``Value``) " +
    "VALUES ('WIXUI_EXITDIALOGOPTIONALCHECKBOX', '1')")
}

# Type 210 is 18 (run an .exe the product installs, by its File key) plus 192 (start it and do
# not wait for it), so the installer closes while the app keeps running. The install is per
# user and not elevated, so the app runs as the user.
Invoke-Sql $db ("INSERT INTO ``CustomAction`` (``Action``, ``Type``, ``Source``, ``Target``) " +
  "VALUES ('GcOpenApp', 210, '$fileKey', '')")

# Ordering 1 runs it before the Finish button's EndDialog event (999) closes the wizard.
Invoke-Sql $db ("INSERT INTO ``ControlEvent`` " +
  "(``Dialog_``, ``Control_``, ``Event``, ``Argument``, ``Condition``, ``Ordering``) " +
  "VALUES ('ExitDialog', 'Finish', 'DoAction', 'GcOpenApp', " +
  "'WIXUI_EXITDIALOGOPTIONALCHECKBOX = 1 AND NOT Installed', 1)")

# Reads the changes back before writing them, to check every one landed.
$events = Get-Rows $db ('SELECT `Event`, `Argument` FROM `ControlEvent` ' +
  'WHERE `Dialog_` = ''ExitDialog'' AND `Control_` = ''Finish''') 2
$action = @(Get-Rows $db 'SELECT `Action`, `Type`, `Source` FROM `CustomAction`' 3 |
  Where-Object { $_.C[0] -eq 'GcOpenApp' })
$text = Get-Rows $db 'SELECT `Property`, `Value` FROM `Property`' 2 |
  Where-Object { $_.C[0] -eq 'WIXUI_EXITDIALOGOPTIONALCHECKBOXTEXT' }
if (-not ($events | Where-Object { $_.C[0] -eq 'DoAction' -and $_.C[1] -eq 'GcOpenApp' })) {
  throw 'The Finish button does not run GcOpenApp'
}
if ($action.Count -ne 1 -or $action[0].C[2] -ne $fileKey) { throw 'GcOpenApp does not run the app' }
if (-not $text) { throw 'The checkbox has no text' }

Invoke-Com $db 'Commit' 'InvokeMethod' | Out-Null
[void][Runtime.InteropServices.Marshal]::ReleaseComObject($db)
Write-Output "Finish opens $fileKey (GrainCraft Studio.exe) when its checkbox is ticked"
