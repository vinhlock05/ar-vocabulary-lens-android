param(
    [string[]]$Tasks = @('assembleDebug', 'testDebugUnitTest', 'lintDebug'),
    [string]$SdkPath = '',
    [string]$JavaHome = ''
)
$ErrorActionPreference = 'Stop'
$projectPath = $PSScriptRoot
if (-not $JavaHome) {
    $bundledJava = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
    $JavaHome = if (Test-Path -LiteralPath $bundledJava) { $bundledJava } else { $env:JAVA_HOME }
}
if (-not $JavaHome -or -not (Test-Path -LiteralPath (Join-Path $JavaHome 'bin\java.exe'))) {
    throw 'Install Android Studio or provide -JavaHome pointing to JDK 17 or 21.'
}
if (-not $SdkPath) {
    $SdkPath = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
}
if (-not (Test-Path -LiteralPath $SdkPath)) { throw 'Android SDK not found. Provide -SdkPath.' }
$escapedSdk = $SdkPath.Replace('\','/').Replace(':','\:')
[System.IO.File]::WriteAllText((Join-Path $projectPath 'local.properties'),"sdk.dir=$escapedSdk`n",[System.Text.UTF8Encoding]::new($false))
$modelPath = Join-Path $projectPath 'app\src\main\assets\efficientdet-lite0.tflite'
$expectedModel = '0720BF247BD76E6594EA28FA9C6F7C5242BE774818997DBBEFFC4DA460C723BB'
if (-not (Test-Path -LiteralPath $modelPath)) { throw 'Bundled model is missing. See THIRD_PARTY.md for its source.' }
if ((Get-FileHash -LiteralPath $modelPath -Algorithm SHA256).Hash -ne $expectedModel) { throw 'Model checksum does not match the pinned model.' }
$wrapperPath = Join-Path $projectPath 'gradle\wrapper\gradle-wrapper.jar'
if ((Get-FileHash -LiteralPath $wrapperPath -Algorithm SHA256).Hash -ne '81A82AAEA5ABCC8FF68B3DFCB58B3C3C429378EFD98E7433460610FECD7AE45F') {
    throw 'Gradle Wrapper checksum mismatch.'
}
Push-Location $projectPath
try {
    # Relative classpath avoids the Windows batch launcher issue with Vietnamese directory names.
    & (Join-Path $JavaHome 'bin\java.exe') '-Dfile.encoding=UTF-8' -classpath 'gradle/wrapper/gradle-wrapper.jar' org.gradle.wrapper.GradleWrapperMain --no-daemon --max-workers=2 @Tasks
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE" }
} finally { Pop-Location }
