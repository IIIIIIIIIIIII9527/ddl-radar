param([string]$Serial="emulator-5684", [string]$Sdk="$env:LOCALAPPDATA\DDL-Radar\sdk")
$ErrorActionPreference="Stop"
if ($Serial -notmatch '^emulator-\d+$') {throw 'Use a test emulator'}
$tools=Join-Path $Sdk 'build-tools\36.0.0'
if(!(Test-Path $tools)){$tools=Join-Path $Sdk 'android-16'}
$platform=Join-Path $Sdk 'platforms\android-36\android.jar'
if(!(Test-Path $platform)){$platform=Join-Path $Sdk 'android-36\android.jar'}
$adb=Join-Path $Sdk 'platform-tools\adb.exe'
$work=Join-Path $env:LOCALAPPDATA ('DDL-Radar\tests\'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory "$work\classes" -Force | Out-Null
Push-Location $work
try {
    javac -encoding UTF-8 --release 8 -classpath $platform -d classes "$PSScriptRoot\src\Recurrence.java" "$PSScriptRoot\src\LearningStats.java" "$PSScriptRoot\src\NoticeReview.java" "$PSScriptRoot\src\StudyPlan.java" "$PSScriptRoot\src\FocusSession.java" "$PSScriptRoot\src\FocusStats.java" "$PSScriptRoot\src\Schedule.java" "$PSScriptRoot\src\Agenda.java" "$PSScriptRoot\src\Transfer.java" "$PSScriptRoot\src\Store.java" "$PSScriptRoot\src\Task.java" "$PSScriptRoot\src\Dashboard.java" "$PSScriptRoot\src\PageSlice.java" "$PSScriptRoot\src\Deadline.java" "$PSScriptRoot\src\Notice.java" "$PSScriptRoot\src\DeepSeek.java" "$PSScriptRoot\tests\RadarTest.java" "$PSScriptRoot\tests\CycleStatsTest.java" "$PSScriptRoot\tests\PhaseFiveTest.java" "$PSScriptRoot\tests\PhaseSixTest.java"
    if($LASTEXITCODE){throw 'Compilation failed'}
    java -cp "$tools\lib\d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $platform --output tests.jar @((Get-ChildItem -Recurse -Filter *.class).FullName)
    if($LASTEXITCODE){throw 'D8 failed'}
    & $adb -s $Serial shell "rm -f /data/local/tmp/radar-tests.jar"
    & $adb -s $Serial push tests.jar /data/local/tmp/radar-tests.jar
    if($LASTEXITCODE){throw 'Push failed'}
    & $adb -s $Serial shell "chmod 444 /data/local/tmp/radar-tests.jar && CLASSPATH=/data/local/tmp/radar-tests.jar app_process / cn.ddlradar.app.RadarTest"
    if($LASTEXITCODE){throw 'Android tests failed'}
} finally { Pop-Location }
