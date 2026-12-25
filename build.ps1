#requires -Version 7.0
<#
  Build directly with Android SDK tools. No network access or Gradle needed.
  The signing key generated here is for local testing only. Never distribute .local/.
#>
param(
    [string] $JavaHome=$env:JAVA_HOME,
    [string] $AndroidJar="$env:ANDROID_HOME\platforms\android-36\android.jar",
    [string] $BuildTools="$env:ANDROID_HOME\build-tools\36.0.0",
    [string] $Local="$PSScriptRoot\.local"
)
$ErrorActionPreference = 'Stop'
function Invoke-CheckedTool {
    param([string] $File, [string[]] $Arguments)
    & $File @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$File returned $LASTEXITCODE" }
}
$java = Join-Path $JavaHome 'bin\java.exe'
$javac = Join-Path $JavaHome 'bin\javac.exe'
$jar = Join-Path $JavaHome 'bin\jar.exe'
$aapt = Join-Path $BuildTools 'aapt2.exe'
$main = Join-Path $PSScriptRoot 'app\src\main'
$run = Join-Path $Local ([Guid]::NewGuid().ToString('N'))
$apk = Join-Path $Local 'QuietTimer-1.3.0.apk'
$ks = Join-Path $Local 'local-test.p12'
$pw = Join-Path $Local 'local-test.password'
foreach ($file in $java,$javac,$jar,$aapt,$AndroidJar) {
    if (!(Test-Path -LiteralPath $file)) {throw "File missing: $file"}
}
foreach ($d in 'gen','classes','tests','dex') {
    New-Item -ItemType Directory -Force -Path "$run\$d" | Out-Null
}

# Compile the platform-independent tests separately. Do not include them in the APK.
$pkg = "$main\java\cn\silentclock\timer"
$tests = @(Get-ChildItem -Path "$PSScriptRoot\tests\*.java" -File | ForEach-Object FullName)
Invoke-CheckedTool $javac (@('--release','8','-encoding','UTF-8','-cp',$AndroidJar,'-d',"$run\tests",
        "$pkg\TimerMath.java","$pkg\Plan.java","$pkg\PlaybackPolicy.java","$pkg\VideoPolicy.java") + $tests)
foreach ($test in 'TimerMathTest','PlanTest','PlaybackPolicyTest','VideoPolicyTest') {
    Invoke-CheckedTool $java @('-cp',"$run\tests","cn.silentclock.timer.$test")
}

# The Android Gradle plugin normally inserts the package name and build variables.
$manifest = [IO.File]::ReadAllText("$main\AndroidManifest.xml").Replace('<manifest xmlns:', '<manifest package="cn.silentclock.timer" xmlns:')
[IO.File]::WriteAllText("$run\AndroidManifest.xml", $manifest)
Invoke-CheckedTool $aapt @('compile','--dir',"$main\res",'-o',"$run\resources.zip")
Invoke-CheckedTool $aapt @('link','-I',$AndroidJar,'--manifest',"$run\AndroidManifest.xml",
    '--java',"$run\gen",'--min-sdk-version','26','--target-sdk-version','36',
    '--version-code','4','--version-name','1.3.0','-o',"$run\unsigned.apk","$run\resources.zip")
$sources = @(Get-ChildItem -Path "$main\java","$run\gen" -Recurse -File -Filter '*.java' | ForEach-Object FullName)
Invoke-CheckedTool $javac (@('-source','8','-target','8','-encoding','UTF-8','-bootclasspath',"$AndroidJar;$BuildTools\core-lambda-stubs.jar",
    '-d',"$run\classes") + $sources)
Invoke-CheckedTool $jar @('cf',"$run\classes.jar",'-C',"$run\classes",'.')
Invoke-CheckedTool $java @('-cp',"$BuildTools\lib\d8.jar",'com.android.tools.r8.D8','--release',
    '--min-api','26','--lib',$AndroidJar,'--output',"$run\dex","$run\classes.jar")
Invoke-CheckedTool $jar @('u0f',"$run\unsigned.apk",'-C',"$run\dex",'classes.dex')
Invoke-CheckedTool "$BuildTools\zipalign.exe" @('-f','4',"$run\unsigned.apk","$run\aligned.apk")

if (!(Test-Path -LiteralPath $ks) -and !(Test-Path -LiteralPath $pw)) {
    [IO.File]::WriteAllText($pw, [Guid]::NewGuid().ToString('N') + [Guid]::NewGuid().ToString('N'))
}
if (!(Test-Path -LiteralPath $pw)) { throw 'Missing local test key password file.' }
$env:QUIET_TIMER_STORE_PASS = [IO.File]::ReadAllText($pw).Trim()
try {
    if (!(Test-Path -LiteralPath $ks)) {
        Invoke-CheckedTool "$JavaHome\bin\keytool.exe" @('-genkeypair','-storetype','PKCS12','-keystore',$ks,
            '-storepass:env','QUIET_TIMER_STORE_PASS','-alias','quiettimer','-keyalg','RSA','-keysize','3072',
            '-validity','10000','-dname','CN=QuietTimer Local Test')
    }
    Invoke-CheckedTool $java @('-jar',"$BuildTools\lib\apksigner.jar",'sign','--ks',$ks,
        '--ks-pass','env:QUIET_TIMER_STORE_PASS','--v4-signing-enabled','false','--out',$apk,"$run\aligned.apk")
} finally { $env:QUIET_TIMER_STORE_PASS = $null }
Invoke-CheckedTool $java @('-jar',"$BuildTools\lib\apksigner.jar",'verify','--verbose','--print-certs',$apk)
Invoke-CheckedTool "$BuildTools\zipalign.exe" @('-c','4',$apk)
Invoke-CheckedTool $aapt @('dump','badging',$apk)
Get-FileHash -LiteralPath $apk -Algorithm SHA256 | Format-List
