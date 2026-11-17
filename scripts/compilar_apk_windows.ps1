# Ejecutar con PowerShell desde la raíz del proyecto.
# Requiere Android Studio (SDK 35) instalado y Java 17, o JAVA_HOME configurado.
$ErrorActionPreference = 'Stop'
Set-Location (Resolve-Path (Join-Path $PSScriptRoot '..'))
$gradleVersion = '8.9'
$gradlePath = Join-Path $PSScriptRoot "gradle-$gradleVersion\bin\gradle.bat"
if (!(Test-Path $gradlePath)) {
    $zip = Join-Path $PSScriptRoot "gradle-$gradleVersion-bin.zip"
    Write-Host "Descargando Gradle $gradleVersion..."
    Invoke-WebRequest -Uri "https://services.gradle.org/distributions/gradle-$gradleVersion-bin.zip" -OutFile $zip
    Expand-Archive -LiteralPath $zip -DestinationPath $PSScriptRoot -Force
    Remove-Item $zip
}
if (!$env:ANDROID_HOME -and !$env:ANDROID_SDK_ROOT) {
    $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
    if (Test-Path $sdk) { $env:ANDROID_HOME = $sdk }
}
& $gradlePath ':app:testDebugUnitTest' ':app:assembleDebug' '--no-daemon'
if ($LASTEXITCODE -ne 0) { throw 'Error compilando. Revisa las dependencias/SDK/JDK.' }
Write-Host 'APK listo: app\build\outputs\apk\debug\app-debug.apk'
