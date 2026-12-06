# Builds a replacement for the tested LibNine runtime jar without changing PackagedBotania.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$LibNineSource,
    [Parameter(Mandatory)][string]$LibNineJar,
    [Parameter(Mandatory)][string]$Java8Home
)

$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../..')).Path
$original = (Resolve-Path -LiteralPath $LibNineJar).Path
$license = (Resolve-Path -LiteralPath (Join-Path $LibNineSource 'LICENSE.md')).Path
$expectedHash = '70DB06743282BE7E028A6EA725E9C4DF19603DC66D7971A3D53E8AE61C3B2716'
if ((Get-FileHash -LiteralPath $original -Algorithm SHA256).Hash -ne $expectedHash) {
    throw 'This patch builder requires the original LibNine 1.2.2 runtime jar used in the rejoin test.'
}

# ForgeGradle's reobf task has already resolved the matching Minecraft 1.12.2 toolchain.
$buildLog = Join-Path $repo 'build/reobfJar/log.txt'
$mappings = Join-Path $repo 'build/createMcpToSrg/output.tsrg'
$classpath = Get-Content -LiteralPath $buildLog | Where-Object { $_ -match '^Classpath: ' } |
    ForEach-Object { $_.Substring('Classpath: '.Length) }
$tool = $classpath | Where-Object { $_ -match '[\\/]SpecialSource-[^\\/]+\.jar$' } | Select-Object -First 1
$libraries = @($classpath | Where-Object {
    $_ -match '[\\/](forge-1\.12\.2-.*-recomp|netty-all-.*|guava-.*|log4j-api-.*|jsr305-.*)\.jar$'
})
if (!$tool -or $libraries.Count -ne 5 -or !(Test-Path -LiteralPath $mappings)) {
    throw 'Run the PackagedBotania ForgeGradle reobfJar task to prepare the 1.12.2 build tools first.'
}
foreach ($path in @($tool) + $libraries) {
    if (!(Test-Path -LiteralPath $path -PathType Leaf)) { throw "Missing compiler library: $path" }
}

$relative = 'build/libnine-rejoin/' + [Guid]::NewGuid().ToString('N')
$work = Join-Path $repo $relative
$classes = Join-Path $work 'classes'
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$javaFiles = @('client/L9ClientProxy.java', 'network/PacketServerSyncTileEntity.java') | ForEach-Object {
    "src/main/java/io/github/phantamanta44/libnine/$_"
}
$sources = foreach ($javaFile in $javaFiles) {
    $target = Join-Path $work $javaFile
    New-Item -ItemType Directory -Path (Split-Path -Parent $target) -Force | Out-Null
    Copy-Item -LiteralPath (Join-Path $LibNineSource $javaFile) -Destination $target
    $target
}
$patch = Join-Path $PSScriptRoot 'rejoin.patch'
& git -C $repo apply --whitespace=nowarn "--directory=$relative" -- $patch
if ($LASTEXITCODE -ne 0) { throw 'LibNine sources do not match the expected 1.2.2 source.' }

$compileCp = (@($original) + $libraries) -join [IO.Path]::PathSeparator
& (Join-Path $Java8Home 'bin/javac.exe') -encoding UTF-8 -cp $compileCp -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'LibNine compilation failed.' }
$devJar = Join-Path $work 'classes-mcp.jar'
$srgJar = Join-Path $work 'classes-srg.jar'
& (Join-Path $Java8Home 'bin/jar.exe') cf $devJar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Could not package compiled classes.' }
& (Join-Path $Java8Home 'bin/java.exe') -cp "$tool$([IO.Path]::PathSeparator)$compileCp" `
    net.md_5.specialsource.SpecialSource --in-jar $devJar --out-jar $srgJar --srg-in $mappings --live
if ($LASTEXITCODE -ne 0) { throw 'Could not remap the compiled classes for the installed game.' }

Add-Type -AssemblyName System.IO.Compression.FileSystem
$out = Join-Path $work 'libnine-1.12.2-1.2.2-rejoin-fix.jar'
Copy-Item -LiteralPath $original -Destination $out
$compiled = [IO.Compression.ZipFile]::OpenRead($srgJar)
try {
    $replacement = [IO.Compression.ZipFile]::Open($out, [IO.Compression.ZipArchiveMode]::Update)
    try {
        $patched = @($compiled.Entries | Where-Object { $_.FullName -match '\.class$' })
        if ($patched.Count -ne 5) { throw 'Unexpected compiled class list.' }
        foreach ($entry in $patched) {
            $existing = $replacement.GetEntry($entry.FullName)
            if (!$existing) { throw "Unexpected class: $($entry.FullName)" }
            $existing.Delete()
            $src = $entry.Open()
            try {
                $dst = $replacement.CreateEntry($entry.FullName).Open()
                try { $src.CopyTo($dst) } finally { $dst.Dispose() }
            } finally { $src.Dispose() }
        }
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($replacement, $license, 'META-INF/LICENSE-libnine.md') | Out-Null
    } finally { $replacement.Dispose() }
} finally { $compiled.Dispose() }

$dist = Join-Path $repo 'build/libs'
New-Item -ItemType Directory -Path $dist -Force | Out-Null
$deliverable = Join-Path $dist (Split-Path -Leaf $out)
Copy-Item -LiteralPath $out -Destination $deliverable -Force
Get-Item -LiteralPath $deliverable
