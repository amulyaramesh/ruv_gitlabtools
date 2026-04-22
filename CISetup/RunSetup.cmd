@echo off
FOR /F %%a IN ('echo prompt $E ^| cmd') DO SET "ESC=%%a"
echo %ESC%[94mPrepares the environment to setup ASFTools, and runs the setup.%ESC%[0m
echo Requires 
echo - 7Zip is required to extract files.
echo   7Zip can be downloaded from https://7-zip.de/download.html
echo - Java available via environment variable JAVA_HOME
echo   If no JAVA_HOME is set, Java is automatically downloaded
echo   from https://cdn.azul.com/zulu/bin/zulu11.45.27-ca-jdk11.0.10-win_x64.zip
echo   and extracted.
echo - Groovy available via environment variable GROOVY_HOME
echo   If no GROOVY_HOME is set, Groovy is automatically downloaded
echo   from https://groovy.jfrog.io/artifactory/dist-release-local/groovy-zips/apache-groovy-binary-4.0.20.zip
echo   and extracted.
echo - A user with all access priviliges in the CI/CD application that are required to execute the activities.
echo Start with "RunSetup.cmd"
echo   Example: RunSetup.cmd

SET ZIPTOOL="C:\Program Files\7-Zip\7z.exe"
SET CURRENTPATH="%~dp0"
IF %CURRENTPATH:~-2,-1%==\ (
    SET CURRENTPATH="%CURRENTPATH:~1,-2%"
)
SET JDKPATH=%CURRENTPATH%\jdk
SET JDKDOWLOADURL=https://cdn.azul.com/zulu/bin/zulu11.45.27-ca-jdk11.0.10-win_x64.zip
SET JDKZIP=%JDKPATH%.zip
SET GROOVYPATH=%CURRENTPATH%\groovy
SET GROOVYDOWLOADURL=https://groovy.jfrog.io/artifactory/dist-release-local/groovy-zips/apache-groovy-binary-4.0.20.zip
SET GROOVYZIP=%GROOVYPATH%.zip

echo.
echo.
echo %ESC%[94mGet JDK if not available%ESC%[0m
IF "-%JAVA_HOME%-"=="--" (
    IF NOT EXIST %JDKPATH% (
        echo Download and unzip JDK from %JDKDOWLOADURL%
        curl.exe -L --output %JDKZIP% --url %JDKDOWLOADURL%
        %ZIPTOOL% x -aoa -tzip %JDKZIP% -r
        move zulu11* %JDKPATH%
        del /F /Q %JDKZIP%
    )
    echo Set JAVA_HOME to %JDKPATH%
    set JAVA_HOME=%JDKPATH%
) else (
    echo Use existing Java from %JAVA_HOME%
)

echo.
echo.
echo %ESC%[94mGet Groovy if not available%ESC%[0m
IF "-%GROOVY_HOME%-"=="--" (
    IF NOT EXIST %GROOVYPATH% (
        echo Download and unzip Groovy from %GROOVYDOWLOADURL%
        curl.exe -L --output %GROOVYZIP% --url %GROOVYDOWLOADURL%
        %ZIPTOOL% x -aoa -tzip %GROOVYZIP% -r
        move groovy-* %GROOVYPATH%
        del /F /Q %GROOVYZIP%
    )
    echo Set GROOVY_HOME to %GROOVYPATH%
    set GROOVY_HOME=%GROOVYPATH%
) else (
    echo Use existing Groovy from %GROOVY_HOME%
)

echo.
echo.
echo %ESC%[94mExtract sources required to run setup Groovy script%ESC%[0m
%ZIPTOOL% x -aoa -tzip citools-*-source.zip -r

echo.
echo.
echo %ESC%[94mRun setup Groovy script%ESC%[0m
echo "%GROOVY_HOME%\bin\groovy.bat" -cp ".\CISetup\src;.\CITools\src" .\CISetup\src\com\sf\asfcisetup\Setup.groovy %CURRENTPATH%
"%GROOVY_HOME%\bin\groovy.bat" -cp ".\CISetup\src;.\CITools\src" .\CISetup\src\com\sf\asfcisetup\Setup.groovy %CURRENTPATH%

