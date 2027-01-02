param(
    [string]$PreviousApk,
    [string]$Sdk = "$env:LOCALAPPDATA\DDL-Radar\sdk",
    [string]$Jdk = $(if($env:JAVA_HOME){$env:JAVA_HOME}else{"C:\Program Files\Java\jdk-21"})
)
# Verify the exact tested build. Do not rebuild, sign, tag, or publish it here.
$ErrorActionPreference = 'Stop'
$tools = Join-Path $Sdk 'build-tools\36.0.0'
if (!(Test-Path $tools)) { $tools = Join-Path $Sdk 'android-16' }
$apk = Join-Path $PSScriptRoot 'DDL-Radar.apk'
[xml]$manifest = Get-Content -LiteralPath "$PSScriptRoot\AndroidManifest.xml" -Raw
$version = $manifest.manifest.versionName
$code = [int]$manifest.manifest.versionCode
if ($version -notmatch '^\d+\.\d+(\.\d+)?$' -or $code -lt 1) {throw 'Invalid version'}

function Get-RadarCertificate([string]$Path) {
    $result = & "$Jdk\bin\java.exe" -jar "$tools\lib\apksigner.jar" verify --verbose --print-certs $Path
    if ($LASTEXITCODE -ne 0 -or !($result -match '^Verified using v2 scheme .*: true$') -or
        !($result -match '^Verified using v3 scheme .*: true$')) {throw "Missing valid APK signatures for $Path"}
    $digest = @($result -match '^Signer #\d+ certificate SHA-256 digest: [a-fA-F0-9]{64}$')
    if ($digest.Count -ne 1) {throw 'Expected one APK signing certificate'}
    return $digest[0]
}
function Get-RadarVersion([string]$Path) {
    $info = & "$tools\aapt2.exe" dump badging $Path
    if ($LASTEXITCODE -ne 0 -or $info[0] -notmatch "^package: name='cn\.ddlradar\.app' versionCode='(\d+)' versionName='([^']+)'") {
        throw "Unexpected Android package in $Path"
    }
    return @{Code=[int]$Matches[1];Name=$Matches[2]}
}

$cert = Get-RadarCertificate $apk
$actual = Get-RadarVersion $apk
if ($actual.Code -ne $code -or $actual.Name -ne $version) {throw 'Build does not match AndroidManifest.xml'}
if ($PreviousApk) {
    if ((Get-RadarCertificate $PreviousApk) -ne $cert) {throw 'Signing certificate changed'}
    if ((Get-RadarVersion $PreviousApk).Code -ge $code) {throw 'Version code must increase'}
    Write-Output 'Upgrade package and signing certificate verified'
}

$dir = Join-Path $PSScriptRoot "build\release\v$version"
New-Item -ItemType Directory -Force -Path $dir | Out-Null
$name = "DDL-Radar-$version.apk"
$output = Join-Path $dir $name
$sha = (Get-FileHash -Algorithm SHA256 -LiteralPath $apk).Hash
Copy-Item -LiteralPath $apk -Destination $output -Force
if ((Get-FileHash -Algorithm SHA256 -LiteralPath $output).Hash -ne $sha) {throw 'Copy verification failed'}
Set-Content -LiteralPath "$output.sha256" -Value "$sha  $name" -Encoding ascii
Write-Output $output
Write-Output $sha
