package com.sf.asfcitools

//Expects the following tools as part of the Docker image:
//  NodeJS incl. yarn, typescript and SFDX CLI
//  ASFDXTools linked into SFDX CLI
//Expects the following environment parameter:
//  ACTION
//  BRANCH
//  CI_CRED_TOKEN
//  CI_JOB_NAME
//  CI_JOB_STARTED_AT
//  CI_PROJECT_URL
//  JOB_ID
//  NODE_OPTIONS
//  PROJECT_ID
//  SERVICENOW_CLIENTID
//  SERVICENOW_CLIENTSECRET
//  SERVICENOW_PASSWORD
//  SERVICENOW_USERNAME
//  SFDXCLIFLAGS
//  SRC_REP_KEY
//Expects the following command line parameter:
//  workspaceDir
//  configDir
class HandleALMEvent {

    /**
     * Run main
     */
    static void main(final String[] args) throws Exception {
        Output.logTitle('HandleALMEvent')

        if ( ( null == args) || (2 > args.length ) ) {
            Output.logError('Missing 2 argument: WORKSPACE CONFIGDIR.')
            Output.logError('The current directory must be the same as contained in WORKSPACE.')
            System.exit(-1)//Should end in plan error
        }

        System.out.println('Parameters are:')
        String workspaceDir = args[0]
        System.out.println('  workspaceDir: ' + workspaceDir)
        String configDir = args[1]
        System.out.println('  configDir: ' + configDir)

        Map<String, String> env = new HashMap<String, String>()
        env.put('WORKSPACE', workspaceDir)
        env.put('CONFIGDIR', configDir)

        if ( ! new File(env.WORKSPACE).exists() ) {
            new File(env.WORKSPACE).mkdir()
        }

        List<String> envVariables = ['ACTION',
                                     'BRANCH',
                                     'CI_CRED_TOKEN',
                                     'CI_JOB_NAME',
                                     'CI_JOB_STARTED_AT',
                                     'CI_PROJECT_URL',
                                     'JOB_ID',
                                     'NODE_OPTIONS',
                                     'PROJECT_ID',
                                     'SERVICENOW_CLIENTID',
                                     'SERVICENOW_CLIENTSECRET',
                                     'SERVICENOW_PASSWORD',
                                     'SERVICENOW_USERNAME',
                                     'SFDXCLIFLAGS',
                                     'SRC_REP_KEY']
        def systemEnv = System.getenv()
        System.out.println('Environment is:')
        for ( String envVariable : envVariables) {
            String envValue = systemEnv.get(envVariable)
            env.put(envVariable, envValue)
            if ( (! envVariable.toLowerCase().contains('token')) &&
                 (! envVariable.toLowerCase().contains('secret')) &&
                 (! envVariable.toLowerCase().contains('password')) ) {
                System.out.println('  ' + envVariable + ': ' + envValue)
            }
            else {
                System.out.println('  ' + envVariable + ': ' + 'XXX')
            }
        }

        HandleALMEvent hj = new HandleALMEvent(env)
        hj.runBuild()
    }

    private Map<String, String> env = null
    private Object ciConfig = null
    private Map<String, String> jobConfig = null

    HandleALMEvent(Map<String, String> env) {
        this.env = env
    }

    /**
     * Ends the plan execution after printing a message
     * @param message
     */
    private static void error(String message) {
        Output.logError(message)
        System.exit(-1)
    }

    /**
     * Echos environment variables
     */
    private void echoEnvironment() {
        env.put('RELSOURCEDIR', '')
        env.put('ABSSOURCEDIR', env.WORKSPACE)
        env.put('RELTEMPDIR', 'temp')
        env.put('ABSTEMPDIR', FileTools.joinPath([env.WORKSPACE, env.RELTEMPDIR]))

        System.out.println('CI tools version: '                                   + '4.2. Please consider to use ASFDX version 4.2.')
        System.out.println('WORKSPACE: '                                          + env.WORKSPACE)
        System.out.println('CONFIGDIR: '                                          + env.CONFIGDIR)

        System.out.println('RELSOURCEDIR: '                                       + env.RELSOURCEDIR)
        System.out.println('ABSSOURCEDIR: '                                       + env.ABSSOURCEDIR)
        System.out.println('RELTEMPDIR: '                                         + env.RELTEMPDIR)
        System.out.println('ABSTEMPDIR: '                                         + env.ABSTEMPDIR)

        System.out.println('ACTION: '                                             + env.ACTION)
        System.out.println('BRANCH: '                                             + env.BRANCH)
        System.out.println('CI_JOB_NAME: '                                        + env.CI_JOB_NAME)
        System.out.println('CI_JOB_STARTED_AT: '                                  + env.CI_JOB_STARTED_AT)
        System.out.println('CI_PROJECT_URL: '                                     + env.CI_PROJECT_URL)
        System.out.println('JOB_ID: '                                             + env.JOB_ID)
        System.out.println('NODE_OPTIONS: '                                       + env.NODE_OPTIONS)
        System.out.println('PROJECT_ID: '                                         + env.PROJECT_ID)
        System.out.println('SERVICENOW_CLIENTID: '                                + env.SERVICENOW_CLIENTID)
        System.out.println('SERVICENOW_USERNAME: '                                + env.SERVICENOW_USERNAME)
        System.out.println('SFDXCLIFLAGS: '                                       + env.SFDXCLIFLAGS)
        System.out.println('SRC_REP_KEY: '                                        + env.SRC_REP_KEY)
    }

    /**
     * Returns the current workspace
     * @return
     */
    private String pwd() {
        return env.WORKSPACE
    }

    /**
     * Define the job configuration, which is dynamically created from other information
     * Determines which tools are located where. Tools are taken from the image where possible to avoid
     * their installation during job execution, which saves time.
     * @return dynamic job configuration JSON
     */
    private Map<String, String> defineJobConfig() {
        Map<String, String> jobConfig = [:]
        jobConfig['GIT_COMMAND'] = env.GIT_COMMAND

        jobConfig['GROOVY_COMMAND'] = 'groovy'

        return jobConfig
    }

    //Echos job config
    private echoJobConfig() {
        System.out.println('Git Command: ' + jobConfig['GIT_COMMAND'])

        System.out.println('Groovy Command: ' + jobConfig['GROOVY_COMMAND'])
    }

    //Runs main build process
    private void runBuild() {
        Output.logLevel1Section('Prepare')
        try {
            Output.logLevel2Section('Echo environment')
            echoEnvironment()

            Output.logLevel2Section('Load CI config')
            ciConfig = CI.loadCIConfig(FileTools.joinPath([env.CONFIGDIR, 'ciconfig.json']))
            CI.echoCIConfig(ciConfig)

            Output.logLevel2Section('Define job config')
            jobConfig = defineJobConfig()
            echoJobConfig()
        }
        catch (err) {
            error(err.getMessage())
        }

        if ( env.ACTION == 'pushbranch' ) {
            Output.logLevel1Section('ALM event ' + env.ACTION)
            try {
                CI.handleBranchPushedEvent(ciConfig, jobConfig, env)
                ServiceNow.handleBranchPushedEvent(ciConfig, jobConfig, env)
            }
            catch (err) {
                error(err.getMessage())
            }
        }
    }
}

