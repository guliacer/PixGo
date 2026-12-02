[CmdletBinding()]
param(
    [ValidateSet('Debug', 'Release', 'Baseline', 'Lock')]
    [string]$Mode = 'Debug',
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$repoRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$lock = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $repoRoot 'version-lock.json') | ConvertFrom-Json
$appConfig = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $repoRoot 'app\build.gradle.kts')
$catalog = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $repoRoot 'gradle\libs.versions.toml')
$wrapper = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $repoRoot 'gradle\wrapper\gradle-wrapper.properties')
$database = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $repoRoot 'app\src\main\java\com\pixgo\app\data\PixGoDatabase.kt')

function Get-Sha256([string]$Path) {
    $stream = [IO.File]::OpenRead($Path)
    $sha = [Security.Cryptography.SHA256]::Create()
    try { return [BitConverter]::ToString($sha.ComputeHash($stream)).Replace('-', '').ToLowerInvariant() }
    finally { $sha.Dispose(); $stream.Dispose() }
}
function Get-TextSha256([string]$Path) {
    $normalized = [IO.File]::ReadAllText($Path).Replace("`r`n", "`n")
    $sha = [Security.Cryptography.SHA256]::Create()
    try { return [BitConverter]::ToString($sha.ComputeHash([Text.Encoding]::UTF8.GetBytes($normalized))).Replace('-', '').ToLowerInvariant() }
    finally { $sha.Dispose() }
}
function Read-Value([string]$Text, [string]$Pattern) {
    $match = [regex]::Match($Text, $Pattern)
    if (-not $match.Success) { throw "Missing build setting: $Pattern" }
    return $match.Groups[1].Value
}

function Assert-Equal([string]$Name, $Actual, $Expected) {
    if ([string]$Actual -cne [string]$Expected) {
        throw "Version lock mismatch for ${Name}: actual=$Actual expected=$Expected. Review the release change before updating version-lock.json."
    }
}

Assert-Equal 'applicationId' (Read-Value $appConfig 'applicationId\s*=\s*"([^"]+)"') $lock.applicationId
Assert-Equal 'versionName' (Read-Value $appConfig 'versionName\s*=\s*"([^"]+)"') $lock.versionName
Assert-Equal 'versionCode' (Read-Value $appConfig 'versionCode\s*=\s*(\d+)') $lock.versionCode
foreach ($sdkSetting in @('compileSdk', 'targetSdk', 'minSdk')) {
    Assert-Equal $sdkSetting (Read-Value $appConfig ($sdkSetting + '\s*=\s*(\d+)')) $lock.$sdkSetting
}
Assert-Equal 'buildTools' (Read-Value $appConfig 'buildToolsVersion\s*=\s*"([^"]+)"') $lock.buildTools
Assert-Equal 'Java target' (Read-Value $appConfig 'sourceCompatibility\s*=\s*JavaVersion.VERSION_(\d+)') $lock.javaTarget
Assert-Equal 'Kotlin JVM target' (Read-Value $appConfig 'jvmTarget\s*=\s*"(\d+)"') $lock.javaTarget
foreach ($tool in @('agp', 'kotlin', 'ksp', 'hilt', 'room')) {
    Assert-Equal $tool (Read-Value $catalog ('(?m)^' + $tool + '\s*=\s*"([^"]+)"')) $lock.toolchain.$tool
}
Assert-Equal 'Compose BOM' (Read-Value $catalog '(?m)^compose-bom\s*=\s*"([^"]+)"') $lock.toolchain.composeBom
Assert-Equal 'Gradle' (Read-Value $wrapper 'gradle-([\d.]+)-bin\.zip') $lock.toolchain.gradle
Assert-Equal 'Room schema version' (Read-Value $database 'const val VERSION\s*=\s*(\d+)') $lock.databaseVersion
$catalogHash = Get-TextSha256 (Join-Path $repoRoot 'gradle\libs.versions.toml')
Assert-Equal 'dependency catalog SHA-256' $catalogHash $lock.versionCatalogSha256
$schemaPath = Join-Path $repoRoot ('app\schemas\com.pixgo.app.data.PixGoDatabase\' + $lock.databaseVersion + '.json')
$schemaHash = Get-TextSha256 $schemaPath
Assert-Equal 'Room schema SHA-256' $schemaHash $lock.databaseSchemaSha256
$releaseConfig = Read-Value $appConfig '(?s)\bbuildTypes\s*\{.*?\brelease\s*\{([^{}]*)'
if ($releaseConfig -notmatch 'isMinifyEnabled\s*=\s*true' -or $releaseConfig -notmatch 'isShrinkResources\s*=\s*true') {
    throw 'Release builds must enable minify and resource shrinking.'
}
Write-Host ("Version lock verified: PixGo {0} (code {1}), Room {2}." -f $lock.versionName, $lock.versionCode, $lock.databaseVersion)
if ($Mode -eq 'Lock') { return }

$jdkCandidates = @($env:PIXGO_JAVA_HOME, $env:JAVA_HOME)
foreach ($programRoot in @($env:ProgramFiles, ${env:ProgramFiles(x86)})) {
    if ($programRoot) { $jdkCandidates += Join-Path $programRoot 'Android\Android Studio\jbr' }
}
$javaCommand = Get-Command java.exe -ErrorAction SilentlyContinue
if ($javaCommand) { $jdkCandidates += Split-Path -Parent (Split-Path -Parent $javaCommand.Source) }
$selectedJdk = $null
foreach ($candidate in ($jdkCandidates | Where-Object { $_ } | Select-Object -Unique)) {
    if ((Test-Path -LiteralPath (Join-Path $candidate 'bin\java.exe')) -and
        (Test-Path -LiteralPath (Join-Path $candidate 'bin\javac.exe'))) {
        $releaseFile = Join-Path $candidate 'release'
        if (Test-Path -LiteralPath $releaseFile) {
            $releaseText = Get-Content -Raw -LiteralPath $releaseFile
            $majorMatch = [regex]::Match($releaseText, 'JAVA_VERSION="(\d+)')
            if ($majorMatch.Success -and [int]$majorMatch.Groups[1].Value -ge [int]$lock.javaTarget) {
                $selectedJdk = $candidate
                break
            }
        }
    }
}
if (-not $selectedJdk) { throw 'A JDK 17 or newer is required. Set PIXGO_JAVA_HOME to its installation directory.' }
# Process-local fallback: persistent machine environment settings are untouched.
$env:JAVA_HOME = $selectedJdk
Write-Host ('JDK: ' + $selectedJdk)

$gradleArguments = @('--console=plain')
if ($Offline) { $gradleArguments += '--offline' }
switch ($Mode) {
    'Debug' { $gradleArguments += ':app:assembleDebug', ':app:lintDebug' }
    'Release' { $gradleArguments += ':app:lintRelease', ':app:assembleRelease' }
    'Baseline' { $gradleArguments += ':app:assembleDebug', ':app:lintDebug', ':app:assembleRelease' }
}
Push-Location $repoRoot
try {
    & (Join-Path $repoRoot 'gradlew.bat') @gradleArguments
    if ($LASTEXITCODE -ne 0) { throw "Gradle validation failed with exit code $LASTEXITCODE." }
} finally {
    Pop-Location
}
if ($Mode -eq 'Debug') { return }

$releaseDirectory = Join-Path $repoRoot 'app\build\outputs\apk\release'
$metadata = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $releaseDirectory 'output-metadata.json') | ConvertFrom-Json
Assert-Equal 'APK applicationId' $metadata.applicationId $lock.applicationId
if (@($metadata.elements).Count -ne 1) { throw 'Expected a single universal release APK.' }
$element = $metadata.elements[0]
Assert-Equal 'APK versionName' $element.versionName $lock.versionName
Assert-Equal 'APK versionCode' $element.versionCode $lock.versionCode
$apkPath = [IO.Path]::GetFullPath((Join-Path $releaseDirectory $element.outputFile))
if (-not $apkPath.StartsWith($releaseDirectory + '\', [StringComparison]::OrdinalIgnoreCase) -or $apkPath -match '(?i)debug') {
    throw 'Release APK must be inside the release output directory and have no debug name.'
}
$apk = Get-Item -LiteralPath $apkPath
if ($apk.Length -le 0 -or $apk.Length -gt 20MB) { throw 'Release APK is empty or exceeds the 20 MiB release limit.' }
if ($apk.Length -gt 15MB) { Write-Warning 'Release APK exceeds the recommended 15 MiB size.' }

$sdkDirectory = $env:ANDROID_HOME
if (-not $sdkDirectory) { $sdkDirectory = $env:ANDROID_SDK_ROOT }
$localProperties = Join-Path $repoRoot 'local.properties'
if (-not $sdkDirectory -and (Test-Path -LiteralPath $localProperties)) {
    $sdkDirectory = (Read-Value (Get-Content -Raw -LiteralPath $localProperties) '(?m)^sdk\.dir=(.+)') -replace '\\(.)', '$1'
    $sdkDirectory = $sdkDirectory.Trim()
}
if (-not $sdkDirectory) { throw 'Set ANDROID_HOME or local.properties before verifying the release APK.' }
$buildToolsDirectory = Join-Path $sdkDirectory ('build-tools\' + $lock.buildTools)
$aapt = Join-Path $buildToolsDirectory 'aapt2.exe'
$badging = (& $aapt dump badging $apkPath) -join "`n"
if ($LASTEXITCODE -ne 0) { throw 'Could not inspect the release APK manifest.' }
if ($badging -match 'application-debuggable') { throw 'Release APK is marked debuggable.' }
Assert-Equal 'manifest package' (Read-Value $badging "package: name='([^']+)'") $lock.applicationId
Assert-Equal 'manifest versionName' (Read-Value $badging "versionName='([^']+)'") $lock.versionName
Assert-Equal 'manifest versionCode' (Read-Value $badging "versionCode='([^']+)'") $lock.versionCode

$apksigner = Join-Path $buildToolsDirectory 'apksigner.bat'
if (Test-Path -LiteralPath (Join-Path $repoRoot 'keystore.properties')) {
    & $apksigner verify $apkPath
    if ($LASTEXITCODE -ne 0) { throw 'Configured release signing could not be verified.' }
    Write-Host 'Release APK signature verified.'
} else {
    Write-Warning 'Release APK is unsigned; configure release signing before distribution.'
    return
}
$distributionPath = Join-Path $releaseDirectory ('pixgo-' + $lock.versionName + '.apk')
if ($apkPath -ne $distributionPath) { Copy-Item -LiteralPath $apkPath -Destination $distributionPath -Force }
$apkHash = Get-Sha256 $distributionPath
[IO.File]::WriteAllText((Join-Path $releaseDirectory 'checksums.txt'), ($apkHash + '  ' + [IO.Path]::GetFileName($distributionPath) + "`n"), [Text.UTF8Encoding]::new($false))
Write-Host ('Release APK: ' + $distributionPath)
Write-Host ('Size: ' + [math]::Round($apk.Length / 1MB, 2) + ' MiB')
Write-Host ('SHA-256: ' + $apkHash)