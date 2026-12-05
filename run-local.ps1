$savedPassword = [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User')
if ([string]::IsNullOrEmpty($savedPassword)) {
    throw 'DB_PASSWORD is missing from the User environment variables.'
}

$env:DB_PASSWORD = $savedPassword
& (Join-Path $PSScriptRoot 'mvnw.cmd') spring-boot:run
exit $LASTEXITCODE
