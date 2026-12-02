[CmdletBinding()]
param(
    [switch]$Check,
    [switch]$Apply,
    [string]$SqlAdminUser = 'sa'
)

$ErrorActionPreference = 'Stop'
if ($Check -eq $Apply) { throw 'Choose exactly one: -Check or -Apply.' }
$repo = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
if (!(Test-Path -LiteralPath (Join-Path $repo '.n08-dev.local.properties') -PathType Leaf)) {
    throw 'Use an approved isolated dev database configured in this checkout.'
}

$priorUser = $env:N08_FINAL_SQL_ADMIN_USER
$priorPassword = $env:N08_FINAL_SQL_ADMIN_PASSWORD
$secure = $null
Push-Location $repo
try {
    if ($Apply) {
        $secure = Read-Host "SQL password for $SqlAdminUser (hidden)" -AsSecureString
        $env:N08_FINAL_SQL_ADMIN_USER = $SqlAdminUser
        $env:N08_FINAL_SQL_ADMIN_PASSWORD = [Net.NetworkCredential]::new('local', $secure).Password
    }
    $mode = if ($Apply) { '--apply' } else { '--check' }
    $classpath = Join-Path $repo 'target/n08-final-classpath.txt'
    & .\mvnw.cmd -q compile dependency:build-classpath "-Dmdep.outputFile=$classpath"
    if ($LASTEXITCODE -ne 0) { throw 'Maven failed before opening a SQL connection.' }
    $cp = "target/classes;" + [IO.File]::ReadAllText($classpath).Trim()
    $java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { 'java' }
    & $java -cp $cp com.quanlynhakhoa.config.phattrien.FinalDevSql $mode
    if ($LASTEXITCODE -ne 0) { throw 'Final SQL integration failed. Inspect the reported migration or grant.' }
} finally {
    $env:N08_FINAL_SQL_ADMIN_USER = $priorUser
    $env:N08_FINAL_SQL_ADMIN_PASSWORD = $priorPassword
    if ($null -ne $secure) { $secure.Dispose() }
    Pop-Location
}
