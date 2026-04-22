package com.sf.asfcisetup

import com.sf.asfcisetup.general.Context
import com.sf.asfcisetup.gitlab.CISetup
import groovy.json.JsonSlurper

import com.sf.asfcitools.FileTools
import com.sf.asfcitools.Output

//Expects the following tools:
//  Git: should be in the path
//Expects the following environment parameter:
//  CI_CRED_TOKEN
//Expects the following command line parameter:
//  Directory containing the setup zip files. Default is the current directory.
//  Temporary directory. Default is the same as working directory. If specified, also the working directory needs to be specified.

/**
 * The Setup main class.
 */
class Setup {
    /**
     * Run main
     */
    static void main(final String[] args) throws Exception {
        Output.logTitle('Setup')

        String workingDir = null
        if ( ( null == args) || (0 == args.length ) ) {
            workingDir = new File(".").getAbsolutePath()
            workingDir = workingDir.replaceAll("\\\\", '/')
            if ( workingDir.endsWith('/.') ) {
                workingDir = workingDir.substring(0, workingDir.lastIndexOf('/.'))
            }
        }
        else {
            workingDir = args[0]
            workingDir = workingDir.replaceAll("\\\\", '/')
        }

        String tempDir = null
        if ( ( null == args) || (0 == args.length ) || (1 == args.length ) ) {
            tempDir = workingDir
        }
        else {
            tempDir = args[1]
            tempDir = tempDir.replaceAll("\\\\", '/')
        }

        Output.logNormal('Parameters are:')
        Output.logNormal('  workingDir: ' + workingDir)

//For testing, copy each time the config file to the working dir
//so it can be changed in the original location, but is available
//during tests in the working directory.
File copyFrom = new File("C:/Projects/G-GitLab/gitlabtools/CISetup/cisetup.json")
File copyTo = new File("${workingDir}/cisetup.json")
System.out.println("Warning: Copy ${copyFrom.absolutePath} to ${copyTo.absolutePath} to avoid manual steps when testing.")
if ( copyFrom.absolutePath != copyTo.absolutePath ) {
    FileTools.copyFile(copyFrom.absolutePath, copyTo.absolutePath)
}

        Setup setup = new Setup(workingDir, tempDir)
        setup.runSetup()
    }

    String workingDir;
    String tempDir;

    Setup(String workingDir, String tempDir) {
        this.workingDir = workingDir
        this.tempDir = tempDir
    }

    /**
     * Loads the CI setup config file
     * @param env
     */
    Object loadSetupConfig(Map<String, String> env) {
        String configFilePath = FileTools.joinPath([this.workingDir, 'cisetup.json'])
        File file = new File(configFilePath)
        if (file.exists() && file.isFile()) {
            String configuration = file.getText('UTF-8')

            //Read the first time, just to get the settings
            JsonSlurper slurper = new JsonSlurper()
            Object initial = slurper.parseText(configuration)
            Map<String, Object> settings = initial['settings']

            //Resolve settings
            configuration = FileTools.resolveVariables(configuration, settings, env);

            //Now re-parse after all settings have been resolved
            return slurper.parseText(configuration)
        }
        else {
            throw new RuntimeException('Could not find file ' + configFilePath)
        }
    }

    /**
     * Initialize the setup environment.
     */
    void initEnvironment() {
        Map<String, String> env = new HashMap<String, String>()
        env.put('WORKINGDIR', this.workingDir)
        env.put('TEMPDIR', this.tempDir)

        List<String> envVariables = ['CI_CRED_TOKEN']
        Map<String, String> systemEnv = System.getenv()
        for ( String envVariable : envVariables) {
            String envValue = systemEnv.get(envVariable)
            env.put(envVariable, envValue)
        }

        Object setupConfig = loadSetupConfig(env)

        Map<String, String> jobConfig = new HashMap<String, String>()
        jobConfig.put('GIT_COMMAND', 'git')

        Context.createInstance(env, jobConfig, setupConfig)
    }

    /**
     * Echos environment variables
     */
    void echoEnvironment() {
        Output.logNormal('WORKINGDIR: ' + this.workingDir)
        Output.logNormal('TEMPDIR:    ' + this.tempDir)
        Output.logNormal('')
        Output.logNormal('env/WORKINGDIR: ' + Context.instance.env()['WORKINGDIR'])
        Output.logNormal('env/TEMPDIR:    ' + Context.instance.env()['TEMPDIR'])
        Output.logNormal('')
        Output.logNormal('jobConfig/GIT_COMMAND: ' + Context.instance.jobConfig()['GIT_COMMAND'])
        Output.logNormal('')
        Output.logNormal('ciConfig: ' + Context.instance.ciConfig().toString())
    }

    /**
     * Ends the plan execution after printing a message
     * @param message
     */
    private static void error(String message) {
        Output.logError(message)
        System.exit(-1)
    }

    //Runs main setup process
    private void runSetup() {
        Output.logLevel1Section('Prepare')
        try {
            Output.logLevel2Section('Initialize environment')
            initEnvironment()

            Output.logLevel2Section('Echo environment')
            echoEnvironment()
        }
        catch (err) {
            error(err.getMessage())
        }

        Output.logLevel1Section('Run setup')
        CISetup.runSetup()

        Output.logLevel1Section('Ready.')
    }
}
