param(
    [string]$Sdk = "$env:LOCALAPPDATA\DDL-Radar\sdk",
    [string]$Jdk = $(if($env:JAVA_HOME){$env:JAVA_HOME}else{"C:\Program Files\Java\jdk-21"})
)
$ErrorActionPreference = 'Stop'
$bt = Join-Path $Sdk 'build-tools\36.0.0'
if (!(Test-Path $bt)) { $bt = Join-Path $Sdk 'android-16' }
$platform = Join-Path $Sdk 'platforms\android-36\android.jar'
if (!(Test-Path $platform)) { $platform = Join-Path $Sdk 'android-36\android.jar' }
$java = "$Jdk\bin\java.exe"
$keys = "$env:LOCALAPPDATA\DDL-Radar\signing"
$build = Join-Path $env:LOCALAPPDATA ('DDL-Radar\build\'+[guid]::NewGuid().ToString('N'))
$apk = Join-Path $PSScriptRoot 'DDL-Radar.apk'
function Invoke-RadarTool($program) {
    & $program @args
    if ($LASTEXITCODE -ne 0) {throw "Failed: $program ($LASTEXITCODE)"}
}
New-Item -ItemType Directory -Force $build,"$build\classes",$keys | Out-Null
Push-Location $build
try {
    Copy-Item "$PSScriptRoot\res","$PSScriptRoot\assets","$PSScriptRoot\AndroidManifest.xml" . -Recurse
    & "$PSScriptRoot\ocr-deps.ps1" -CacheDir "$env:LOCALAPPDATA\DDL-Radar\ocr"
    Invoke-RadarTool "$bt\aapt2.exe" compile --dir res -o res.zip
    Invoke-RadarTool "$bt\aapt2.exe" link -I $platform --manifest AndroidManifest.xml --java . -A assets -o base.apk res.zip
    $sources = (Get-ChildItem "$PSScriptRoot\src\*.java").FullName
    Invoke-RadarTool "$Jdk\bin\javac.exe" -encoding UTF-8 --release 8 -classpath "$platform;classes.jar" -d classes cn\ddlradar\app\R.java @sources
    Invoke-RadarTool "$Jdk\bin\jar.exe" cf code.jar -C classes .
    Invoke-RadarTool $java -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $platform --output . code.jar classes.jar
    Invoke-RadarTool "$Jdk\bin\jar.exe" uf base.apk classes.dex lib
    Invoke-RadarTool "$bt\zipalign.exe" -f 4 base.apk aligned.apk
    # Windows DPAPI protects the password under the current Windows account.
    if (!(Test-Path "$keys\pass.dpapi")) {
        if (Test-Path "$keys\release.p12") {throw 'Restore the original signing password'}
        $bytes = New-Object byte[] 32
        [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force | ConvertFrom-SecureString | Set-Content "$keys\pass.dpapi"
    }
    $secure = Get-Content "$keys\pass.dpapi" | ConvertTo-SecureString
    $env:RADAR_BUILD_PASSWORD = [Net.NetworkCredential]::new('',$secure).Password
    if (!(Test-Path "$keys\release.p12")) {
        Invoke-RadarTool "$Jdk\bin\keytool.exe" -genkeypair -alias radar -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=DDL Radar" -storetype PKCS12 -keystore "$keys\release.p12" "-storepass:env" RADAR_BUILD_PASSWORD
    }
    Invoke-RadarTool $java -jar "$bt\lib\apksigner.jar" sign --ks "$keys\release.p12" --ks-pass env:RADAR_BUILD_PASSWORD --v4-signing-enabled false --out signed.apk aligned.apk
    Invoke-RadarTool $java -jar "$bt\lib\apksigner.jar" verify --verbose signed.apk
    Invoke-RadarTool "$bt\aapt2.exe" dump permissions signed.apk
    Copy-Item signed.apk $apk -Force
    Get-FileHash $apk | Format-List
} finally {
    $env:RADAR_BUILD_PASSWORD = $null
    Pop-Location
}
