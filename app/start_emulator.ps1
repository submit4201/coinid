# start_emulator.ps1
# Script to automate creation, starting, and deployment of NumisEdge on the Android Emulator.

# Ensure SSL trust store is configured to use the custom combined truststore (including Norton CA)
$env:_JAVA_OPTIONS = "-Djavax.net.ssl.trustStore=""$PSScriptRoot\norton_cacerts.jks"" -Djavax.net.ssl.trustStorePassword=changeit"

# Resolve absolute path to the android executable
$androidPath = "$env:USERPROFILE\.gemini\antigravity\bin\android.exe"
if (-not (Test-Path $androidPath)) {
    $androidPath = "android" # Fallback if already in PATH
}

# Resolve adb path
$adbPath = "C:\Users\ben\AppData\Local\Android\Sdk\platform-tools\adb.exe"

$apkPath = "app/build/outputs/apk/debug/app-debug.apk"

# Check if a physical device or running emulator is already connected and online
if (Test-Path $adbPath) {
    # Filter out emulators (typically starting with 'emulator-' or loopback IPs) to target the physical phone
    $physicalDevices = @( & $adbPath devices | Where-Object { $_ -match "\bdevice\b" } | Where-Object { $_ -notmatch "emulator-" -and $_ -notmatch "127.0.0.1" } )
    
    if ($physicalDevices.Count -gt 0) {
        # Extract the serial number (first token of the device line)
        $serial = $physicalDevices[0].Split("`t")[0].Trim()
        Write-Host "Detected physical device serial: $serial" -ForegroundColor Green
        Write-Host "Deploying NumisEdge APK directly to physical device..." -ForegroundColor Cyan
        if (Test-Path $apkPath) {
            & $androidPath run --apks=$apkPath --device=$serial
            Write-Host "Application successfully deployed and started on your device!" -ForegroundColor Green
            exit 0
        } else {
            Write-Error "Could not find compiled APK at $apkPath. Please run gradlew assembleDebug first."
            exit 1
        }
    }
}

Write-Host "No physical devices online. Checking for existing virtual devices using: $androidPath" -ForegroundColor Cyan
$emulators = @( & $androidPath emulator list | Where-Object { $_ -ne "" } )

$emulatorName = "medium_phone"

if ($emulators.Count -eq 0) {
    Write-Host "No emulators found. Creating a new virtual device using the 'medium_phone' profile..." -ForegroundColor Yellow
    & $androidPath emulator create medium_phone
    if ($LASTEXITCODE -ne 0) {
        Write-Error "Failed to create the emulator. Please ensure you have internet access and the Android SDK is configured."
        exit $LASTEXITCODE
    }
    $emulatorName = "medium_phone"
} else {
    # Select the first available emulator from the list
    $emulatorName = $emulators[0].ToString().Trim()
    Write-Host "Found existing emulator: $emulatorName" -ForegroundColor Green
}

Write-Host "Starting emulator '$emulatorName'..." -ForegroundColor Cyan
Write-Host "This command will return when the emulator is fully booted." -ForegroundColor Gray
& $androidPath emulator start $emulatorName
if ($LASTEXITCODE -ne 0) {
    Write-Error "Failed to start the emulator."
    exit $LASTEXITCODE
}

Write-Host "Emulator is ready. Deploying NumisEdge APK..." -ForegroundColor Cyan
$apkPath = "app/build/outputs/apk/debug/app-debug.apk"

if (Test-Path $apkPath) {
    & $androidPath run --apks=$apkPath
    Write-Host "Application successfully deployed and started!" -ForegroundColor Green
} else {
    Write-Error "Could not find compiled APK at $apkPath. Please run gradlew assembleDebug first."
}
