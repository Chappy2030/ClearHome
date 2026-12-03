# Installs Clear Home on the Roku TV (it must be in developer mode; see README.md).
#   powershell -ExecutionPolicy Bypass -File roku\install.ps1 -Password <your developer password>
param(
    [Parameter(Mandatory = $true)][string]$Password,
    [string]$Roku = '192.168.6.170'
)
$zip = Join-Path $PSScriptRoot 'ClearHome-Roku.zip'
if (-not (Test-Path $zip)) { & (Join-Path $PSScriptRoot 'build.ps1') }
$out = & curl.exe -s --digest -u "rokudev:$Password" -F "mysubmit=Install" -F "archive=@$zip" "http://$Roku/plugin_install"
$msg = [regex]::Matches($out, "<font color=`"red`">([^<]*)</font>") | ForEach-Object { $_.Groups[1].Value }
if ($msg) { $msg } elseif ($out) { 'Sent. The channel should open on the TV now.' } else { "No answer from $Roku. Is developer mode on, and is the address right?" }
