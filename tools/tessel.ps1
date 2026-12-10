[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidateSet('Fast', 'Validate', 'Debug', 'Deploy', 'Profile', 'SigningCheck', 'Release')]
    [string]$Task,
    [string]$Python = 'python',
    [string[]]$Tests = @('*MenuPatchInteractionTest*', '*TestReleaseChannelTest*', '*Arsenal*Test*'),
    [switch]$ConfigurationCache,
    [switch]$Screenshots,
    [string]$Apk,
    [string]$PreviousApk,
    [string]$KeyStore,
    [string]$KeyAlias = 'tessel-test',
    [int]$VersionCode,
    [ValidateSet('experimental', 'stable')]
    [string]$Channel = 'experimental',
    [string]$Notes,
    [string]$Device,
    [string]$SurfaceLayer
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
$outputs = Join-Path (Split-Path $root) 'Builds'
$wrapper = Join-Path $root 'gradlew.bat'
$pin = '9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19'
$packageName = 'com.kreatonik.tessel.debug'

function Invoke-Checked {
    param([string]$Program, [string[]]$Arguments)
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Program exited with code $LASTEXITCODE." }
}

function Invoke-Validation {
    Invoke-Checked $pythonExe @('-B', 'tools/check_tessel.py')
    Invoke-Checked $pythonExe @('-B', 'tools/balance/generate.py', '--check')
    foreach ($suite in @('tools/balance', 'lobbies', 'server', 'accounts')) {
        Invoke-Checked $pythonExe @('-B', '-m', 'unittest', 'discover', '-s', $suite)
    }
    Invoke-Checked $pythonExe @('-B', 'tools/test_frozen_relay.py', 'cmd.exe', '/d', '/c', 'gradlew.bat', 'testDebugUnitTest', '--rerun')
    if ($Screenshots -or $Task -eq 'Release') {
        $runId = [guid]::NewGuid().ToString('N')
        $previews = Join-Path $outputs "Previews/$runId"
        $regression = Join-Path $outputs 'Validation'
        New-Item -ItemType Directory -Force -Path $previews,$regression | Out-Null
        $run = Join-Path $regression $runId
        Copy-Item -LiteralPath 'app/build/test-results/testDebugUnitTest' -Destination $run -Recurse
        Invoke-Checked $wrapper @(
            "-PtesselShotsDir=$previews", '-Pshots', 'testDebugUnitTest',
            '--tests', '*ScreenshotsTankGeometry*', '--tests', '*ScreenshotsProgression*',
            '--tests', '*ScreenshotsArsenal*'
        )
        "Regression XML: $run"
        "Native previews: $previews"
    }
}

function Get-TestApkInfo {
    param([string]$Path)
    $certOutput = Invoke-Checked $apksigner @('verify', '--print-certs', $Path)
    $certs = @($certOutput | ForEach-Object {
        if ($_ -match '^.*Signer.*: certificate SHA-256 digest: ([0-9a-f]{64})$') {
            $Matches[1].ToLowerInvariant()
        }
    } | Select-Object -Unique)
    if ($certs.Count -ne 1 -or $certs[0] -cne $pin) { throw 'APK does not carry the permanent TESSEL test certificate.' }
    $packageLine = Invoke-Checked $aapt @('dump', 'badging', $Path) | Select-Object -First 1
    if ($packageLine -notmatch "^package: name='$([regex]::Escape($packageName))' versionCode='([0-9]+)'") {
        throw 'APK does not have the TESSEL test package identity.'
    }
    [int]$Matches[1]
}

function Assert-PermanentSigner {
    if (!$PreviousApk) { throw 'Specify the previously installed signed APK with PreviousApk.' }
    $previousVersion = Get-TestApkInfo $PreviousApk
    $keytool = (Get-Command keytool.exe -CommandType Application | Select-Object -First 1).Source
    $keyArgs = @('-J-Duser.language=en', '-list', '-v', '-keystore', $KeyStore, '-alias', $KeyAlias)
    if ($passwordFile) { $keyArgs += @('-storepass:file', $passwordFile) }
    $keyOutput = Invoke-Checked $keytool $keyArgs
    $fingerprints = @($keyOutput | ForEach-Object {
        if ($_ -match '^\s+SHA256:\s+([0-9A-F:]+)\s*$') { $Matches[1].Replace(':', '').ToLowerInvariant() }
    })
    if (-not ($keyOutput -match '^Entry type: PrivateKeyEntry$') -or
        $fingerprints.Count -lt 1 -or $fingerprints[0] -cne $pin) {
        throw 'The signing alias does not match the previous TESSEL build.'
    }
    $previousVersion
}

function New-SignedTestRelease {
    if (!$PreviousApk -or !$KeyStore -or !$KeyAlias -or !$VersionCode -or !$Notes) {
        throw 'Release requires PreviousApk, KeyStore, KeyAlias, VersionCode and Notes.'
    }
    if ($VersionCode -le (Assert-PermanentSigner)) { throw 'VersionCode must be newer than the previous signed APK.' }
    $releaseRoot = Join-Path $outputs 'Releases'
    $releaseDir = Join-Path $releaseRoot "$Channel-$VersionCode"
    if (Test-Path -LiteralPath $releaseDir) { throw "Release output already exists at $releaseDir." }
    Invoke-Validation
    Invoke-Checked $wrapper @("-PtesselTestVersionCode=$VersionCode", 'assembleDebug')
    $input = Join-Path $root 'app/build/outputs/apk/debug/app-debug.apk'
    New-Item -ItemType Directory -Force -Path $releaseRoot | Out-Null
    $staging = Join-Path $releaseRoot ('.tessel-release-' + [guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $staging | Out-Null
    try {
        $asset = "TESSEL-test-$Channel-$VersionCode.apk"
        $signed = Join-Path $staging $asset
        $argsForSigner = @('sign', '--ks', $KeyStore, '--ks-key-alias', $KeyAlias, '--v4-signing-enabled', 'false')
        if ($passwordFile) {
            $argsForSigner += @('--ks-pass', "file:$passwordFile")
        }
        Invoke-Checked $apksigner ($argsForSigner + @('--out', $signed, $input))
        if ((Get-TestApkInfo $signed) -ne $VersionCode) { throw 'Signed APK versionCode does not match the approved build.' }
        $hash = (Get-FileHash -LiteralPath $signed -Algorithm SHA256).Hash.ToLowerInvariant()
        "$hash  $asset" | Set-Content -LiteralPath (Join-Path $staging 'SHA256SUMS') -Encoding ascii
        [ordered]@{
            tag = "tessel-test-$Channel"
            prerelease = ($Channel -eq 'experimental')
            package = $packageName
            versionCode = $VersionCode
            certificateSha256 = $pin
            asset = $asset
            bytes = (Get-Item -LiteralPath $signed).Length
            sha256 = $hash
            notes = $Notes
        } | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $staging 'release.json') -Encoding utf8
        [IO.Directory]::Move($staging, $releaseDir)
        Get-Item -LiteralPath (Join-Path $releaseDir $asset)
    } finally {
        foreach ($name in @("TESSEL-test-$Channel-$VersionCode.apk", 'SHA256SUMS', 'release.json')) {
            $tempFile = Join-Path $staging $name
            if (Test-Path -LiteralPath $tempFile -PathType Leaf) { Remove-Item -LiteralPath $tempFile }
        }
        if (Test-Path -LiteralPath $staging -PathType Container) { Remove-Item -LiteralPath $staging }
    }
}

$passwordFile = $env:TESSEL_SIGN_PASSWORD_FILE
if ($Task -in @('SigningCheck', 'Release') -and !$KeyStore) {
    $signingDir = Join-Path (Split-Path $root) 'Private/Signing'
    $KeyStore = Join-Path $signingDir 'tessel-test-signing.p12'
    if (!$passwordFile) { $passwordFile = Join-Path $signingDir 'keystore-password.txt' }
}
foreach ($fileParameter in @('Apk', 'PreviousApk', 'KeyStore', 'passwordFile')) {
    $value = Get-Variable $fileParameter -ValueOnly
    if ($value) { Set-Variable $fileParameter (Resolve-Path -LiteralPath $value).Path }
}

$originalPath = $env:PATH
$originalSdk = $env:ANDROID_HOME
$originalPython = $env:PYTHON
Push-Location $root
try {
    if (-not $env:ANDROID_HOME) {
        $env:ANDROID_HOME = if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
    }
    $buildTools = Join-Path $env:ANDROID_HOME 'build-tools/37.0.0'
    $apksigner = Join-Path $buildTools 'apksigner.bat'
    $aapt = Join-Path $buildTools 'aapt.exe'
    $adb = Join-Path $env:ANDROID_HOME 'platform-tools/adb.exe'
    $deviceArgs = if ($Device) { @('-s', $Device) } else { @() }
    if ($Task -in @('Fast', 'Validate', 'Debug', 'Release')) {
        $pythonExe = (Get-Command $Python -CommandType Application | Select-Object -First 1).Source
        $env:PYTHON = $pythonExe
    }
    if ($Task -in @('Validate', 'Release') -and -not (Get-Command openssl -CommandType Application -ErrorAction SilentlyContinue)) {
        $git = (Get-Command git.exe -CommandType Application | Select-Object -First 1).Source
        $gitBin = Join-Path (Split-Path (Split-Path $git)) 'mingw64/bin'
        if (!(Test-Path -LiteralPath (Join-Path $gitBin 'openssl.exe'))) { throw 'OpenSSL is required for the local TLS tests.' }
        $env:PATH = "$gitBin;$env:PATH"
    }
    switch ($Task) {
        'Fast' {
            Invoke-Checked $pythonExe @('-B', 'tools/check_tessel.py')
            Invoke-Checked $pythonExe @('-B', 'tools/balance/generate.py', '--check')
            $testArgs = @('testDebugUnitTest')
            if ($ConfigurationCache) { $testArgs = @('--configuration-cache') + $testArgs }
            foreach ($pattern in $Tests) { $testArgs += @('--tests', $pattern) }
            Invoke-Checked $wrapper $testArgs
        }
        'Validate' { Invoke-Validation }
        'Debug' { Invoke-Checked $wrapper @('assembleDebug') }
        'SigningCheck' {
            $previous = Assert-PermanentSigner
            "The local signing alias matches TESSEL build $previous (${packageName})."
        }
        'Deploy' {
            if (!$Apk) { throw 'Deploy requires the path to your verified TESSEL test APK.' }
            $null = Get-TestApkInfo $Apk
            Invoke-Checked $adb ($deviceArgs + @('install', '-r', $Apk))
        }
        'Profile' {
            Invoke-Checked $adb ($deviceArgs + @('shell', 'dumpsys', 'gfxinfo', $packageName, 'framestats'))
            if ($SurfaceLayer) {
                if ($SurfaceLayer -notmatch '^[\w .:/#()\[\]$=-]+$') { throw 'Unexpected SurfaceFlinger layer name.' }
                Invoke-Checked $adb ($deviceArgs + @('shell', 'dumpsys', 'SurfaceFlinger', '--latency', "'$SurfaceLayer'"))
            } else {
                Invoke-Checked $adb ($deviceArgs + @('shell', 'dumpsys', 'SurfaceFlinger', '--list'))
            }
        }
        'Release' { New-SignedTestRelease }
    }
} finally {
    Pop-Location
    $env:PATH = $originalPath
    $env:ANDROID_HOME = $originalSdk
    $env:PYTHON = $originalPython
}
