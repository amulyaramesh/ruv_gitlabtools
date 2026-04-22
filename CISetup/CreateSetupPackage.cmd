@echo off
FOR /F %%a IN ('echo prompt $E ^| cmd') DO SET "ESC=%%a"
echo %ESC%[94mCreates a setup package containing ASFDXTools, ASFDXVSCExt, CITools and PMD, partly as source and binary.%ESC%[0m
echo The correct branches that match to the first parameter must be checked out in all directories specified as parameter.
echo Requires 
echo - 7Zip is required to extract files.
echo   7Zip can be downloaded from https://7-zip.de/download.html
echo Start with "CreateSetupPackage.cmd"
echo   Example: CreateSetupPackage.cmd Version "Path to ASFDXTools" "Path to ASFDXVscExt" "Path to CITools"
echo Parameters
echo   Version: the version that is packaged. Means the version of ASFTools, e.g. 4.2
echo   "Path to ASFDXTools": Path to the directory with these files
echo   "Path to ASFDXVscExt": Path to the directory with these files
echo   "Path to CITools": Path to the directory with these files
echo   "Path to PMD": Path to the directory with PMD rules

FOR /F %%a IN ('echo prompt $E ^| cmd') DO SET "ESC=%%a"

SET ZIPTOOL="C:\Program Files\7-Zip\7z.exe"
SET CURRENTPATH="%cd%"
IF %CURRENTPATH:~-2,-1%==\ (
    SET CURRENTPATH="%CURRENTPATH:~1,-2%"
)
SET ASFDXTOOLS_VERSION=%1%
SET CITOOLS_VERSION=%1%
SET PMD_VERSION=7.7
SET ZIPPATH=..\temp
SET ASFDXTOOLSPATH=%2
SET ASFDXVSCEXTPATH=%3
SET CITOOLSPATH=%4
SET PMDPATH=%5%

IF "-%ASFDXTOOLS_VERSION%-"=="--" (
    echo No ASFDXTools version specified.
    EXIT /B 1
)

IF NOT EXIST ..\temp (
    mkdir ..\temp
)

IF NOT "-%ASFDXTOOLSPATH%-"=="--" (
    echo.
    echo.
    echo %ESC%[94mZip ASFDXTools without binary%ESC%[0m
    IF EXIST %ZIPPATH%\asfdxtools-%ASFDXTOOLS_VERSION%.0-source.zip del /F /Q %ZIPPATH%\asfdxtools-%ASFDXTOOLS_VERSION%.0-source.zip
    %ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\asfdxtools-%ASFDXTOOLS_VERSION%.0-source.zip %ASFDXTOOLSPATH%\*.* -xr!.git -xr!.vscode -xr!node_modules -xr!*.zip
    echo.
    echo.
    echo %ESC%[94mCompile ASFDXTools%ESC%[0m
    cd %ASFDXTOOLSPATH%
    call npm run build-release
    cd %CURRENTPATH%
    copy /Y %ASFDXTOOLSPATH%\asfdxtools*.zip %ZIPPATH%
) else (
    echo %ESC%[91mNo path for ASFDXTools specified.%ESC%[0m
)

IF NOT "-%ASFDXVSCEXTPATH%-"=="--" (
    echo.
    echo.
    echo %ESC%[94mZip ASFDXVscExt without binary%ESC%[0m
    IF EXIST %ZIPPATH%\asfdxvscext-%ASFDXTOOLS_VERSION%.0-source.zip del /F /Q %ZIPPATH%\asfdxvscext-%ASFDXTOOLS_VERSION%.0-source.zip
    %ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\asfdxvscext-%ASFDXTOOLS_VERSION%.0-source.zip %ASFDXVSCEXTPATH%\*.* -xr!.git -xr!.vscode -xr!node_modules -xr!*.vsix -xr!dist
    echo.
    echo.
    echo %ESC%[94mCompile ASFDXVscExt%ESC%[0m
    cd %ASFDXVSCEXTPATH%
    call npm run vscode:package
    cd %CURRENTPATH%
    copy /Y %ASFDXVSCEXTPATH%\*.vsix %ZIPPATH%
) else (
    echo %ESC%[91mNo path for ASFDXVscExt specified.%ESC%[0m
)

IF NOT "-%CITOOLSPATH%-"=="--" (
    echo.
    echo.
    echo %ESC%[94mZip CITools%ESC%[0m
    echo The Zip will also contain pipelines in the repository root,
    echo but most of them will be replaced with content of the template.
    IF EXIST %ZIPPATH%\citools-%CITOOLS_VERSION%.0-source.zip del /F /Q %ZIPPATH%\citools-%CITOOLS_VERSION%.0-source.zip
    %ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\citools-%CITOOLS_VERSION%.0-source.zip %CITOOLSPATH%\*.* -xr!.git -xr!.vscode -xr!.idea -xr!*out -xr!temp* -xr!*.code-workspace -xr!*.iml -xr!test.sh -xr!ciconfig.json
    echo.
    echo.
    echo %ESC%[94mCopy CITools setup%ESC%[0m
    copy /Y %CITOOLSPATH%\CISetup\Readme.md %ZIPPATH%
    copy /Y %CITOOLSPATH%\CISetup\RunSetup.cmd %ZIPPATH%
    copy /Y %CITOOLSPATH%\CISetup\*.json %ZIPPATH%
) else (
    echo %ESC%[91mNo path for CITools specified.%ESC%[0m
)

IF NOT "-%PMDPATH%-"=="--" (
    echo.
    echo.
    echo %ESC%[94mZip PMD rules%ESC%[0m
    IF EXIST %ZIPPATH%\pmdrules-%PMD_VERSION%.0-source.zip del /F /Q %ZIPPATH%\pmdrules-%PMD_VERSION%.0-source.zip
    %ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\pmdrules-%PMD_VERSION%.0-source.zip %PMDPATH%\*.* -xr!.git
) else (
    echo %ESC%[91mNo path for PMD rules specified.%ESC%[0m
)

echo.
echo.
echo %ESC%[94mZip CITools template%ESC%[0m
echo Template zips should contain only text files, as settings are replaced in the files during extraction.
IF EXIST %ZIPPATH%\citools-happysoup-%CITOOLS_VERSION%.0.zip del /F /Q %ZIPPATH%\citools-happysoup-%CITOOLS_VERSION%.0.zip
%ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\citools-happysoup-%CITOOLS_VERSION%.0.zip %CURRENTPATH%\templates\citools-happysoup\*.*
IF EXIST %ZIPPATH%\citools-unlockedpackages-%CITOOLS_VERSION%.0.zip del /F /Q %ZIPPATH%\citools-unlockedpackages-%CITOOLS_VERSION%.0.zip
%ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\citools-unlockedpackages-%CITOOLS_VERSION%.0.zip %CURRENTPATH%\templates\citools-unlockedpackages\*.*

echo.
echo.
echo %ESC%[94mZip Docker template%ESC%[0m
echo Template zips should contain only text files, as settings are replaced in the files during extraction.
IF EXIST %ZIPPATH%\dockerfiles-%ASFDXTOOLS_VERSION%.0.zip del /F /Q %ZIPPATH%\dockerfiles-%ASFDXTOOLS_VERSION%.0.zip
%ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\dockerfiles-%ASFDXTOOLS_VERSION%.0.zip %CURRENTPATH%\templates\dockerfiles\*.*

echo.
echo.
echo %ESC%[94mZip SF Project template%ESC%[0m
echo Template zips should contain only text files, as settings are replaced in the files during extraction.
IF EXIST %ZIPPATH%\sfproject-happysoup.zip del /F /Q %ZIPPATH%\sfproject-happysoup.zip
%ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\sfproject-happysoup.zip %CURRENTPATH%\templates\sfproject-happysoup\*.*
IF EXIST %ZIPPATH%\sfprojectartifacts.zip del /F /Q %ZIPPATH%\sfprojectartifacts.zip
%ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\sfprojectartifacts.zip %CURRENTPATH%\templates\sfprojectartifacts\*.*
IF EXIST %ZIPPATH%\sfprojectbackup.zip del /F /Q %ZIPPATH%\sfprojectbackup.zip
%ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\sfprojectbackup.zip %CURRENTPATH%\templates\sfprojectbackup\*.*
IF EXIST %ZIPPATH%\sfprojectrelease.zip del /F /Q %ZIPPATH%\sfprojectrelease.zip
%ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\sfprojectrelease.zip %CURRENTPATH%\templates\sfprojectrelease\*.*
IF EXIST %ZIPPATH%\sfproject-unlockedpackages-orgindependent.zip del /F /Q %ZIPPATH%\sfproject-unlockedpackages-orgindependent.zip
%ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\sfproject-unlockedpackages-orgindependent.zip %CURRENTPATH%\templates\sfproject-unlockedpackages-orgindependent\*.*
IF EXIST %ZIPPATH%\sfproject-unlockedpackages-orgdependent.zip del /F /Q %ZIPPATH%\sfproject-unlockedpackages-orgdependent.zip
%ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\sfproject-unlockedpackages-orgdependent.zip %CURRENTPATH%\templates\sfproject-unlockedpackages-orgdependent\*.*
IF EXIST %ZIPPATH%\sfproject-unlockedpackages-happysoup.zip del /F /Q %ZIPPATH%\sfproject-unlockedpackages-happysoup.zip
%ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\sfproject-unlockedpackages-happysoup.zip %CURRENTPATH%\templates\sfproject-unlockedpackages-happysoup\*.*

echo.
echo.
echo %ESC%[94mZip all together%ESC%[0m
IF EXIST %ZIPPATH%\CISetup.zip del /F /Q %ZIPPATH%\CISetup.zip
%ZIPTOOL% a -tzip -aoa -r %ZIPPATH%\CISetup.zip %ZIPPATH%\*.* -xr!.git -xr!CISetup.zip
