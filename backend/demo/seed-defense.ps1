param(
    [Parameter(Mandatory = $true)][string]$Container,
    [Parameter(Mandatory = $true)][string]$Database,
    [Parameter(Mandatory = $true)][string]$DatabaseUser,
    [string]$BackendJar
)

$ErrorActionPreference = 'Stop'
if (-not $BackendJar) { $BackendJar = Join-Path $PSScriptRoot '../target/flower-shop-backend-1.0.0.jar' }
Add-Type -AssemblyName System.IO.Compression.FileSystem
$cryptoJar = Join-Path ([IO.Path]::GetTempPath()) ('flower-demo-' + [guid]::NewGuid() + '.jar')
$previousEncoding = $OutputEncoding
try {
    $appJar = [IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $BackendJar).Path)
    try {
        $crypto = @($appJar.Entries | Where-Object { $_.FullName -match '^BOOT-INF/lib/spring-security-crypto-[^/]+\.jar$' })
        if ($crypto.Count -ne 1) { throw 'Spring Security Crypto dependency not found in the backend JAR.' }
        [IO.Compression.ZipFileExtensions]::ExtractToFile($crypto[0], $cryptoJar)
    } finally { $appJar.Dispose() }

    $passwords = @(java -cp $cryptoJar (Join-Path $PSScriptRoot 'DemoPasswords.java'))
    if ($LASTEXITCODE -ne 0 -or $passwords.Count -ne 4) { throw 'Could not generate BCrypt passwords.' }
    $accounts = @('manager1', 'manager2', 'viewer1', 'viewer2')
    $dockerArgs = @('exec', '-i', $Container, 'psql', '-X', '-q', '--set=ON_ERROR_STOP=1', '-U', $DatabaseUser, '-d', $Database)
    for ($i = 0; $i -lt $accounts.Count; $i++) {
        $plain, $hash = $passwords[$i] -split ' ', 2
        if ($plain -notmatch '^[0-9a-f]{32}$' -or $hash -notmatch '^\$2a\$10\$[./A-Za-z0-9]{53}$') {
            throw 'Unexpected BCrypt generator output.'
        }
        $dockerArgs += '--set=' + $accounts[$i] + '_hash=' + $hash
    }

    $OutputEncoding = [Text.UTF8Encoding]::new($false)
    $sql = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $PSScriptRoot 'defense-data.sql')
    $result = @($sql | docker @dockerArgs)
    if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL rolled back the demo load. No credentials were activated.' }
    if ($result -contains 'DEMO_CREATED') {
        Write-Output 'Demo data inserted. Save these temporary passwords securely. They are shown only on first load.'
        for ($i = 0; $i -lt $accounts.Count; $i++) {
            $plain = ($passwords[$i] -split ' ', 2)[0]
            Write-Output ('demo.' + $accounts[$i] + '@example.com  ' + $plain)
        }
    } elseif ($result -contains 'DEMO_ALREADY_EXISTS') {
        Write-Output 'Demo data already exists. The database and existing passwords were left unchanged.'
    } else { throw 'PostgreSQL did not confirm the demo load.' }
} finally {
    $OutputEncoding = $previousEncoding
    if (Test-Path -LiteralPath $cryptoJar) { Remove-Item -LiteralPath $cryptoJar }
}
