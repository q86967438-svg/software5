$ErrorActionPreference = 'Stop'
if (-not $env:JAVA_HOME) {
    $env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac.exe).Source)
    if (-not (Test-Path "$env:JAVA_HOME\bin\java.exe")) { throw 'Set JAVA_HOME to your JDK directory.' }
}
$maven = Get-Command mvn.cmd -ErrorAction SilentlyContinue
if ($maven) {
    & $maven.Source @args
    exit $LASTEXITCODE
}

$cache = Join-Path $PSScriptRoot '..\.runtime'
$launcher = Join-Path $cache 'apache-maven-3.9.11\bin\mvn.cmd'
if (-not (Test-Path -LiteralPath $launcher)) {
    New-Item -ItemType Directory -Path $cache -Force | Out-Null
    $zip = Join-Path $cache 'maven.zip'
    $ProgressPreference = 'SilentlyContinue'
    Invoke-WebRequest -UseBasicParsing -Uri 'https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.11/apache-maven-3.9.11-bin.zip' -OutFile $zip
    $expected = '03e2d65d4483a3396980629f260e25cac0d8b6f7f2791e4dc20bc83f9514db8d0f05b0479e699a5f34679250c49c8e52e961262ded468a20de0be254d8207076'
    $sha = [Security.Cryptography.SHA512]::Create()
    try {
        $hash = [BitConverter]::ToString($sha.ComputeHash([IO.File]::ReadAllBytes($zip))).Replace('-', '')
        if ($hash -ne $expected) { throw 'Maven checksum mismatch' }
    } finally { $sha.Dispose() }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    [IO.Compression.ZipFile]::ExtractToDirectory($zip, $cache)
}
& $launcher @args
exit $LASTEXITCODE
