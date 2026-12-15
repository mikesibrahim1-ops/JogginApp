<#
Puts GoogleService-Info.plist into the unsigned Joggin .ipa from CI, so Buddy Link works.
The plist stays out of the public repo; it is read from ios\Joggin\ on this laptop.

  .\Add-FirebasePlist.ps1 -Ipa "$HOME\Downloads\Joggin-unsigned.ipa"

Writes Joggin.ipa next to the input. Install that one with Sideloadly (free Apple ID).
#>
param(
    [Parameter(Mandatory)] [string] $Ipa,
    [string] $Plist = (Join-Path $PSScriptRoot '..\Joggin\GoogleService-Info.plist')
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem

$Ipa = (Resolve-Path $Ipa).Path
$Plist = (Resolve-Path $Plist).Path
$out = Join-Path (Split-Path $Ipa) 'Joggin.ipa'
Copy-Item $Ipa $out -Force

$zip = [IO.Compression.ZipFile]::Open($out, [IO.Compression.ZipArchiveMode]::Update)
try {
    $app = $zip.Entries | Where-Object { $_.FullName -match '^Payload/[^/]+\.app/Info\.plist$' } | Select-Object -First 1
    if (-not $app) { throw "No Payload/*.app found in $Ipa" }
    $entryName = ($app.FullName -replace 'Info\.plist$', '') + 'GoogleService-Info.plist'
    $zip.GetEntry($entryName)?.Delete()
    [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $Plist, $entryName) | Out-Null
} finally { $zip.Dispose() }

Write-Host "Done: $out (added $entryName)"
