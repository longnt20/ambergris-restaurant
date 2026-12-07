$ErrorActionPreference = 'Stop'

if (-not $env:DB_PASSWORD) {
    $env:DB_PASSWORD = [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User')
}
if (-not $env:DB_PASSWORD) { throw 'DB_PASSWORD is required.' }

$driverRoot = Join-Path ([Environment]::GetFolderPath('UserProfile')) '.m2\repository\com\oracle\database\jdbc'
$driver = Get-ChildItem -LiteralPath $driverRoot -Filter 'ojdbc*.jar' -Recurse -ErrorAction SilentlyContinue |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $driver) { throw 'Oracle JDBC driver is missing from the Maven cache. Build the project first.' }

$projectRoot = Split-Path -Parent $PSScriptRoot
Push-Location $projectRoot
try {
    & java --class-path $driver.FullName 'scripts\ApplyReservationTurnoverMigration.java'
    if ($LASTEXITCODE -ne 0) { throw "Reservation turnover migration failed with exit code $LASTEXITCODE." }
} finally {
    Pop-Location
}
