$accountName = Read-Host 'Ten dang nhap can dat lai mat khau'
if ([string]::IsNullOrWhiteSpace($accountName)) {
    throw 'Username is required.'
}

$first = Read-Host 'Mat khau moi (12-128 ky tu)' -AsSecureString
$second = Read-Host 'Nhap lai mat khau moi' -AsSecureString
$firstPtr = [IntPtr]::Zero
$secondPtr = [IntPtr]::Zero
$newPassword = $null
$confirmation = $null

try {
    $firstPtr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($first)
    $secondPtr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($second)
    $newPassword = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($firstPtr)
    $confirmation = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($secondPtr)
    if ($newPassword -cne $confirmation) { throw 'Passwords do not match.' }
    if ($newPassword.Length -lt 12 -or $newPassword.Length -gt 128) {
        throw 'Password must be 12-128 characters.'
    }

    $dbPassword = [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User')
    if ([string]::IsNullOrEmpty($dbPassword)) { throw 'DB_PASSWORD is missing from User environment variables.' }

    $priorDbPassword = $env:DB_PASSWORD
    $priorResetName = $env:AMBERGRIS_RESET_USERNAME
    $priorResetPassword = $env:AMBERGRIS_RESET_PASSWORD
    $priorProfile = $env:SPRING_PROFILES_ACTIVE
    $priorWebType = $env:SPRING_MAIN_WEB_APPLICATION_TYPE
    $priorDevtools = $env:SPRING_DEVTOOLS_RESTART_ENABLED
    try {
        $env:DB_PASSWORD = $dbPassword
        $env:AMBERGRIS_RESET_USERNAME = $accountName.Trim()
        $env:AMBERGRIS_RESET_PASSWORD = $newPassword
        $env:SPRING_PROFILES_ACTIVE = 'password-reset'
        $env:SPRING_MAIN_WEB_APPLICATION_TYPE = 'none'
        $env:SPRING_DEVTOOLS_RESTART_ENABLED = 'false'
        $commandOutput = & (Join-Path $PSScriptRoot 'mvnw.cmd') -q spring-boot:run 2>&1
        if ($LASTEXITCODE -ne 0 -or -not (@($commandOutput) -match 'AMBERGRIS_PASSWORD_RESET_OK')) {
            throw 'Password reset failed. Check that the account is active and Oracle is reachable.'
        }
        Write-Output 'Password reset completed. You can now log in with the new password.'
    } finally {
        $env:DB_PASSWORD = $priorDbPassword
        $env:AMBERGRIS_RESET_USERNAME = $priorResetName
        $env:AMBERGRIS_RESET_PASSWORD = $priorResetPassword
        $env:SPRING_PROFILES_ACTIVE = $priorProfile
        $env:SPRING_MAIN_WEB_APPLICATION_TYPE = $priorWebType
        $env:SPRING_DEVTOOLS_RESTART_ENABLED = $priorDevtools
    }
} finally {
    if ($firstPtr -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($firstPtr) }
    if ($secondPtr -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($secondPtr) }
    $newPassword = $null
    $confirmation = $null
}
