<#
Builds the Windows installer for Tournament Master 2.

The result is target\installer\<version>\TournamentMasterSetup.exe. It contains the app and its own
copy of Java, so the people who install it need nothing else. The update.properties beside it tells
installed copies about the version. Nothing is published.

Requires JDK 25 or newer and Inno Setup 6 (winget install JRSoftware.InnoSetup).

-Version builds a different version than the one in pom.xml, for trying out updates.
#>
param([string]$Version)

$ErrorActionPreference = 'Stop'
$appName = 'Tournament Master 2'
$project = Split-Path $PSScriptRoot -Parent

# Stops the build if the program that just ran reported a failure
function Assert-Success([string]$step)
{
    if ($LASTEXITCODE -ne 0)
    {
        throw "$step failed with exit code $LASTEXITCODE."
    }
}

# Finds the Inno Setup compiler, which can be installed for one user or for everyone
function Find-InnoSetup
{
    $folders = "$env:LOCALAPPDATA\Programs", ${env:ProgramFiles(x86)}, $env:ProgramFiles
    foreach ($folder in $folders)
    {
        $compiler = Join-Path $folder 'Inno Setup 6\ISCC.exe'
        if (Test-Path $compiler)
        {
            return $compiler
        }
    }
    throw 'Inno Setup 6 was not found. Install it with: winget install JRSoftware.InnoSetup'
}

# Finds jpackage, which comes with the JDK
function Find-JPackage
{
    if ($env:JAVA_HOME)
    {
        $tool = Join-Path $env:JAVA_HOME 'bin\jpackage.exe'
        if (Test-Path $tool)
        {
            return $tool
        }
    }
    return (Get-Command jpackage).Source
}

if (-not $Version)
{
    $Version = ([xml](Get-Content (Join-Path $project 'pom.xml') -Raw)).project.properties.revision
}
if ($Version -notmatch '^\d+\.\d+\.\d+$')
{
    throw "The version must be three numbers, such as 1.0.0, but it is '$Version'."
}

$innoSetup = Find-InnoSetup
$jpackage = Find-JPackage
$output = Join-Path $project "target\installer\$Version"
$build = Join-Path $output 'build'
$modules = Join-Path $output 'modules'
$image = Join-Path $output 'image'

# Always start from nothing, so files from an earlier build can never end up in the installer
if (Test-Path $output)
{
    Remove-Item $output -Recurse -Force
}
New-Item $modules -ItemType Directory -Force | Out-Null

Write-Host "Compiling $appName $Version"
Push-Location $project
try
{
    # Of the JavaFX files, only the Windows ones hold any code
    & .\mvnw.cmd -q -B "-Drevision=$Version" "-Dapp.build.directory=$build" '-Dmaven.test.skip=true' `
        package dependency:copy-dependencies '-DincludeScope=runtime' '-DincludeClassifiers=win' "-DoutputDirectory=$modules"
    Assert-Success 'Compiling'
}
finally
{
    Pop-Location
}
Copy-Item (Join-Path $build "Tournament_Master-$Version.jar") $modules

Write-Host 'Bundling the app with Java'
& $jpackage --type app-image --name $appName --app-version $Version --vendor 'William Shaw' `
    --description $appName --icon (Join-Path $PSScriptRoot 'tournament-master.ico') `
    --module-path $modules --module 'com.example.tournament_master/app.App' `
    --java-options '--enable-native-access=javafx.graphics' --dest $image
Assert-Success 'Bundling'

Write-Host 'Making the installer'
& $innoSetup /Qp "/DAppVersion=$Version" "/DAppImage=$(Join-Path $image $appName)" "/O$output" `
    (Join-Path $PSScriptRoot 'installer.iss')
Assert-Success 'Making the installer'

$installer = Get-Item (Join-Path $output 'TournamentMasterSetup.exe')

# Published beside the installer, so that installed copies can find it and check what they download
$description = "version=$Version", "size=$($installer.Length)",
    "sha256=$((Get-FileHash $installer.FullName -Algorithm SHA256).Hash.ToLower())"
Set-Content (Join-Path $output 'update.properties') $description -Encoding Ascii
Write-Host ('Done: {0} ({1:N0} MB)' -f $installer.FullName, ($installer.Length / 1MB))
