# Binary assets (launcher icons, logo, Gradle wrapper jar) are stored in
# this repo as base64 text (*.b64); decode them back to their real paths
# before building. CI runs the same step.
$root = Split-Path -Parent $PSScriptRoot
Get-ChildItem -Recurse -Filter *.b64 (Join-Path $root assets), (Join-Path $root app/src/main/res), (Join-Path $root gradle/wrapper) | ForEach-Object {
  $dst = $_.FullName -replace '\.b64$', ''
  [IO.File]::WriteAllBytes($dst, [Convert]::FromBase64String((Get-Content $_.FullName -Raw)))
  Write-Host "decoded $dst"
}
