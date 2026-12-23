# Runs every service's tests with JaCoCo and prints line coverage and test counts.
#
# From the repo root, with Docker running and JAVA_HOME pointing at a JDK 21:
#   powershell -ExecutionPolicy Bypass -File services\dev\coverage.ps1
# One or a few services only:
#   powershell -ExecutionPolicy Bypass -File services\dev\coverage.ps1 -Only identity-service,review-service
#
# Every service is measured the same way: all of its main code except the *Application
# class that only holds main(). Coverage gates in the poms are reported, not enforced,
# and failing tests are counted instead of stopping the run.
# Results: target\coverage\summary.csv, Maven logs in target\coverage\<service>.log

param([string[]]$Only)

$ErrorActionPreference = 'Continue'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$mvnw = Join-Path $root 'services\course-catalog-service\mvnw.cmd'
$outDir = Join-Path $root 'target\coverage'
$jacoco = 'org.jacoco:jacoco-maven-plugin:0.8.16'

$services = @('identity-service', 'course-catalog-service', 'content-service',
              'enrollment-assessment-service', 'review-service', 'notification-reporting-service')
$withoutTests = @('api-gateway', 'config-server', 'discovery-server')
if ($Only) { $services = $services | Where-Object { $Only -contains $_ }; $withoutTests = @() }

# Java 21 or newer is required to compile the services.
$mvnVersion = (& $mvnw -v 2>&1 | Out-String)
if ($mvnVersion -notmatch 'Java version: (\d+)' -or [int]$Matches[1] -lt 21) {
    Write-Host 'Maven is not running on Java 21. Set JAVA_HOME to a JDK 21 folder first, for example:' -ForegroundColor Red
    Write-Host '  $env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21..."'
    exit 1
}

# Catalog, review, identity and enrollment start MySQL or Kafka in Docker for their tests.
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Write-Host 'Docker is not installed or not on PATH.' -ForegroundColor Red; exit 1
}
docker info *> $null
if ($LASTEXITCODE -ne 0) { Write-Host 'Docker is not running. Start Docker Desktop first.' -ForegroundColor Red; exit 1 }

New-Item -ItemType Directory -Force -Path $outDir | Out-Null
$results = @()

foreach ($s in $services) {
    $dir = Join-Path $root "services\$s"
    $pom = Join-Path $dir 'pom.xml'
    $log = Join-Path $outDir "$s.log"
    $started = Get-Date
    Write-Host ("Testing {0} ..." -f $s) -NoNewline

    $mvnArgs = @('-f', $pom, '-B', '-ntp',
                 '-Dmaven.test.failure.ignore=true',
                 '-Djacoco.haltOnFailure=false',
                 '-Dtestcontainers.version=1.21.4')   # older versions can't talk to Docker 29
    if (Select-String -Path $pom -Pattern 'jacoco-maven-plugin' -Quiet) {
        $mvnArgs += @('clean', 'verify')
    } else {
        $mvnArgs += @('clean', "${jacoco}:prepare-agent", 'verify', "${jacoco}:report")
    }
    & $mvnw @mvnArgs 2>&1 | Out-File -FilePath $log -Encoding utf8
    $buildOk = -not (Select-String -Path $log -Pattern 'BUILD FAILURE' -Quiet)

    # Test counts from the Surefire reports.
    $tests = 0; $failed = 0; $skipped = 0
    $reports = Join-Path $dir 'target\surefire-reports'
    if (Test-Path $reports) {
        foreach ($f in Get-ChildItem $reports -Filter 'TEST-*.xml') {
            $xml = New-Object System.Xml.XmlDocument
            $xml.Load($f.FullName)
            $suite = $xml.DocumentElement
            $tests   += [int]$suite.tests
            $failed  += [int]$suite.failures + [int]$suite.errors
            $skipped += [int]$suite.skipped
        }
    }

    # Line coverage from the JaCoCo CSV, leaving out the *Application main class.
    $coverage = 'n/a'; $lines = ''
    $csv = Join-Path $dir 'target\site\jacoco\jacoco.csv'
    if (Test-Path $csv) {
        $rows = Import-Csv $csv | Where-Object { $_.CLASS -notmatch 'Application$' }
        $missed  = [int]($rows | Measure-Object -Property LINE_MISSED -Sum).Sum
        $covered = [int]($rows | Measure-Object -Property LINE_COVERED -Sum).Sum
        if ($missed + $covered -gt 0) {
            $coverage = '{0:N1}%' -f (100.0 * $covered / ($missed + $covered))
            $lines = '{0} / {1}' -f $covered, ($missed + $covered)
        }
    }

    if ($buildOk) { $note = '' } else { $note = "build failed, see target\coverage\$s.log" }
    if ($failed -gt 0) { $note = ("$failed failed, see target\coverage\$s.log " + $note).Trim() }
    Write-Host (" {0:N0}s" -f ((Get-Date) - $started).TotalSeconds)

    $results += [pscustomobject]@{
        Service       = $s
        'Line coverage' = $coverage
        'Lines covered' = $lines
        Passed        = $tests - $failed - $skipped
        Failed        = $failed
        Skipped       = $skipped
        Note          = $note
    }
}

foreach ($p in $withoutTests) {
    $results += [pscustomobject]@{
        Service = $p; 'Line coverage' = 'n/a'; 'Lines covered' = ''
        Passed = 0; Failed = 0; Skipped = 0; Note = 'no tests (platform)'
    }
}

$results | Format-Table -AutoSize | Out-String -Width 200 | Write-Host
$results | Export-Csv -Path (Join-Path $outDir 'summary.csv') -NoTypeInformation
Write-Host "Saved to target\coverage\summary.csv"
