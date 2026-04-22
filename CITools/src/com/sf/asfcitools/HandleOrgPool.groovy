package com.sf.asfcitools

import java.util.regex.Matcher

//Expects the following tools as part of the Docker image:
//  Git Latest
//  NodeJS incl. yarn, typescript and SFDX CLI
//  ASFDXTools linked into SFDX CLI
//Expects the following environment parameter:
//  *_CONNECTEDAPPCONSUMERKEY
//  *_CONNECTEDAPPCONSUMERSECRET
//  *_CONNECTEDAPPJWTKEYFILE
//  *_ORGSPECMETADATAPASPHRASE
//  *_PASSWORDSECTOKEN
//  *_SLACKACCESSTOKEN
//  ACTION
//  BRANCH
//  CI_CRED_TOKEN
//  CI_JOB_NAME
//  CI_JOB_STARTED_AT
//  CI_PROJECT_URL
//  CLIENTID
//  CONTAINS
//  DAYS
//  DEPLOYPOLLINTERVAL
//  DURATIONDAYS
//  GITLAB_USER_EMAIL
//  IPRANGES
//  JOB_ID
//  MAILPASSWORD
//  NOANCESTORS
//  NODE_OPTIONS
//  NONAMESPACE
//  ORGDEFINITIONFILE
//  POOLSIZE
//  POSTFIX
//  PROJECT_ID
//  PURPOSE
//  SFDXCLIFLAGS
//  SFDX_*
//  SF_*
//  SLACKACCESSTOKEN
//  SRC_REP_KEY
//  USEDBY
//  USERDEFINITIONFILE
//Expects the following command line parameter:
//  workspaceDir
//  configDir
class HandleOrgPool {

    /**
     * Run main
     */
    static void main(final String[] args) throws Exception {
        Output.logTitle('HandleOrgPool')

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
                                     'CLIENTID',
                                     'CONTAINS',
                                     'DAYS',
                                     'DEPLOYPOLLINTERVAL',
                                     'DURATIONDAYS',
                                     'GITLAB_USER_EMAIL',
                                     'GIT_COMMAND',
                                     'IPRANGES',
                                     'JOB_ID',
                                     'NOANCESTORS',
                                     'NODE_OPTIONS',
                                     'NONAMESPACE',
                                     'ORGDEFINITIONFILE',
                                     'POOLSIZE',
                                     'POSTFIX',
                                     'PROJECT_ID',
                                     'PURPOSE',
                                     'SFDXCLIFLAGS',
                                     'SFDX_COMMAND',
                                     'SRC_REP_KEY',
                                     'USEDBY',
                                     'USERDEFINITIONFILE']
        def systemEnv = System.getenv()
        System.out.println('Environment is:')
        for ( String envVariable : envVariables) {
            String envValue = systemEnv.get(envVariable)
            if ( (! envVariable.toLowerCase().contains('token')) &&
                 (! envVariable.toLowerCase().contains('secret')) &&
                 (! envVariable.toLowerCase().contains('pasword')) ) {
                System.out.println('  ' + envVariable + ': ' + envValue)
            }
            else {
                System.out.println('  ' + envVariable + ': ' + 'XXX')
            }
            env.put(envVariable, envValue)
        }
        for ( Map.Entry<String, String> entry : systemEnv.entrySet() ) {
            if ( entry.getKey().endsWith('_CONNECTEDAPPCONSUMERKEY') ||
                 entry.getKey().endsWith('_CONNECTEDAPPJWTKEYFILE') ||
                 entry.getKey().endsWith('_CONNECTEDAPPCONSUMERSECRET') ||
                 entry.getKey().endsWith('_ORGSPECMETADATAPASPHRASE') ||
                 entry.getKey().endsWith('_PASSWORDSECTOKEN') ||
                 entry.getKey().endsWith('_SLACKACCESSTOKEN') ||
                 entry.getKey().equals('SLACKACCESSTOKEN') ||
                 entry.getKey().equals('MAILPASSWORD')) {
                if ( (null != entry.getValue()) && (! entry.getValue().trim().isEmpty()) ) {
                    env.put(entry.getKey(), entry.getValue())
                    System.out.println('  ' + entry.getKey() + ': ' + 'XXXX')//entry.getValue())
                }
                else {
                    System.out.println('  ' + entry.getKey() + ': is empty')
                }
            }
        }

        for ( Map.Entry<String, String> entry : systemEnv.entrySet() ) {
            if ( entry.getKey().startsWith('SFDX_') ||
                    entry.getKey().startsWith('SF_') ) {
                env.put(entry.getKey(), entry.getValue())
                System.out.println('  ' + entry.getKey() + ': ' + entry.getValue())
            }
        }

        HandleOrgPool hj = new HandleOrgPool(env)
        hj.runBuild()
    }

    private Map<String, String> env = null
    private Object ciConfig = null
    private Map<String, Object> jobConfig = null

    HandleOrgPool(Map<String, String> env) {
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

        System.out.println('CI tools version: '                    + '4.2. Please consider to use ASFDX version 4.2.')
        System.out.println('WORKSPACE: '                           + env.WORKSPACE)
        System.out.println('CONFIGDIR: '                           + env.CONFIGDIR)

        System.out.println('RELSOURCEDIR: '                        + env.RELSOURCEDIR)
        System.out.println('ABSSOURCEDIR: '                        + env.ABSSOURCEDIR)
        System.out.println('RELTEMPDIR: '                          + env.RELTEMPDIR)
        System.out.println('ABSTEMPDIR: '                          + env.ABSTEMPDIR)

        System.out.println('ACTION: '                              + env.ACTION)
        System.out.println('BRANCH: '                              + env.BRANCH)
        System.out.println('CLIENTID: '                            + env.CLIENTID)
        System.out.println('CONTAINS: '                            + env.CONTAINS)
        System.out.println('DAYS: '                                + env.DAYS)
        System.out.println('DEPLOYPOLLINTERVAL: '                  + env.DEPLOYPOLLINTERVAL)
        System.out.println('DURATIONDAYS: '                        + env.DURATIONDAYS)
        System.out.println('GITLAB_USER_EMAIL: '                   + env.GITLAB_USER_EMAIL)
        System.out.println('IPRANGES: '                            + env.IPRANGES)
        System.out.println('JOB_ID: '                              + env.JOB_ID)
        System.out.println('NOANCESTORS: '                         + env.NOANCESTORS)
        System.out.println('NODE_OPTIONS: '                        + env.NODE_OPTIONS)
        System.out.println('NONAMESPACE: '                         + env.NONAMESPACE)
        System.out.println('ORGDEFINITIONFILE: '                   + env.ORGDEFINITIONFILE)
        System.out.println('POOLSIZE: '                            + env.POOLSIZE)
        System.out.println('POSTFIX: '                             + env.POSTFIX)
        System.out.println('PROJECT_ID: '                          + env.PROJECT_ID)
        System.out.println('PURPOSE: '                             + env.PURPOSE)
        System.out.println('SFDXCLIFLAGS: '                        + env.SFDXCLIFLAGS)
        System.out.println('SRC_REP_KEY: '                         + env.SRC_REP_KEY)
        System.out.println('USEDBY: '                              + env.USEDBY)
        System.out.println('USERDEFINITIONFILE: '                  + env.USERDEFINITIONFILE)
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
    private Map<String, Object> defineJobConfig() {
        Map<String, Object> jobConfig = [:]
        jobConfig['GIT_COMMAND'] = env.GIT_COMMAND

        jobConfig['SFDX_COMMAND'] = env.SFDX_COMMAND

        jobConfig['SFDXCLIFLAGS'] = ''
        if ( ( null != env.SFDXCLIFLAGS ) && ( ! env.SFDXCLIFLAGS.trim().isEmpty() ) ) {
            jobConfig['SFDXCLIFLAGS'] = env.SFDXCLIFLAGS.trim()
        }

        Date jobStartTime = CI.getDateFromString(env.CI_JOB_STARTED_AT)
        jobConfig['STARTED_AT'] = jobStartTime
        String jobStartTimeStr = jobStartTime.format('yyyy-MM-dd HH:mm:ss', TimeZone.getTimeZone('UTC'))
        jobConfig['STARTED_AT_STRING'] = jobStartTimeStr

        return jobConfig
    }

    //Echos job config
    private echoJobConfig() {
        System.out.println('Git Command: ' + jobConfig['GIT_COMMAND'])

        System.out.println('Sfdx Command: ' + jobConfig['SFDX_COMMAND'])

        System.out.println('SFDXCLIFLAGS: ' + jobConfig['SFDXCLIFLAGS'])

        System.out.println('SFDX plugin versions: ')
        ExecuteCommand.execCommand(pwd(), [jobConfig['SFDX_COMMAND'], 'plugins'], this.env)
    }

    /**
     * Returns the to branch to use when accessing Jenkins config
     * The branch is the normal PR to branch, except if the PR is for a release or hotfix.
     * Release- and hotfix branches have a detailed release or hotfix number in the branch name,
     * and rather than using these detailed names the configuration used only 'release' resp. 'hotfix'.
     * @param branch
     */
    private String getConfigForToBranch(String branch) {
        String configBranch = branch
        if ( null != env.BRANCH ) {
            if (branch.startsWith('bp-to-')) {
                Matcher matcher = branch =~ /^(bp-to-.*?)\/.*?$/
                if (true == matcher.find()) {
                    configBranch = matcher.group(1)
                }
            }
            else
            if ( env.BRANCH.startsWith('release/' ) ) {
                configBranch = 'release'
            }
            else
            if ( env.BRANCH.startsWith('hotfix/' ) ) {
                configBranch = 'hotfix'
            }
        }
        return configBranch
    }

    /**
     * Updates the build status
     * @param state the new job state for the job (INPROGRESS, FAILED, SUCCESS)
     * @param message optional message or array of messages to attach to the current build
     * @param error optional error object
     */
    private void updateBuildStatus(String state, Object message, Object error) {
        String configBranch = getConfigForToBranch(env.BRANCH)
        String repKey = env.SRC_REP_KEY

        Date currentTime = new Date()
        jobConfig['CURRENT_TIME'] = currentTime
        String currentTimeStr = currentTime.format('yyyy-MM-dd HH:mm:ss', TimeZone.getTimeZone('UTC'))
        jobConfig['CURRENT_TIME_STRING'] = currentTimeStr

        CI.updateBuildStatus(ciConfig, jobConfig, env, repKey, configBranch, state, message, error)
    }

    /**
     * Notify users about job result
     * @param state
     * @param message optional message or array of messages to attach to the current build
     * @param error
     */
    private notifyUsers(String state, Object message, Object error) {
        String configBranch = getConfigForToBranch(env.BRANCH)
        String repKey = env.SRC_REP_KEY
        if ( ciConfig.containsKey('mail') ) {
            Mail.notifyUsers(ciConfig, jobConfig, env, repKey, configBranch, state, message, error)
        }
        if ( ciConfig.containsKey('slack') ) {
            Slack.notifyUsers(ciConfig, jobConfig, env, repKey, configBranch, state, message, error)
        }
        if ( ciConfig.containsKey('teams') ) {
            Teams.notifyUsers(ciConfig, jobConfig, env, repKey, configBranch, state, message, error)
        }
        if ( ciConfig.containsKey('chatter') ) {
            Chatter.notifyUsers(ciConfig, jobConfig, env, repKey, configBranch, state, message, error)
        }
    }

    /**
     * Checks out the source repository
     */
    private void checkoutSrc() {
        String baseDirName = env.ABSSOURCEDIR
        CI.checkoutSrcRepository(ciConfig, jobConfig, env)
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

            updateBuildStatus('INPROGRESS', null, null)
        }
        catch (err) {
            error(err.getMessage())
        }

        Object projects = null
        String mainProject = null

        if ( env.ACTION == 'updatepool' ) {
            Output.logLevel1Section('Update pool')

            try {
                Output.logLevel2Section('Checkout source repository')
                checkoutSrc()

                Output.logLevel2Section('Determine projects to build')
                projects = SfdxProject.getProjects(ciConfig, jobConfig, env)
                mainProject = SfdxProject.getMainProject(projects)

                Output.logLevel2Section('Logout from all orgs')
                SfdxCLI.logoutFromAllOrgs(ciConfig, jobConfig, env)

                Output.logLevel2Section('Login into DevHub')
                SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, FileTools.joinPath([env.ABSSOURCEDIR, mainProject]), 'DevHub')

                //Lock all scratch org pool operations
                //The same lock should happen in e.g. checkout job
                if ( true ) { //lock('scratchorgpools') {
                    Output.logLevel2Section('Update pool for')
                    System.out.println('- SRC_REP_KEY: '          + env.SRC_REP_KEY)
                    System.out.println('- BRANCH: '               + env.BRANCH)
                    System.out.println('- ORGDEFINITIONFILE: '    + env.ORGDEFINITIONFILE)
                    System.out.println('- USERDEFINITIONFILE: '   + env.USERDEFINITIONFILE)
                    System.out.println('- POSTFIX: '              + env.POSTFIX)
                    System.out.println('- POOLSIZE: '             + env.POOLSIZE)
                    System.out.println('- NONAMESPACE: '          + env.NONAMESPACE)
                    System.out.println('- NOANCESTORS: '          + env.NOANCESTORS)
                    System.out.println('- CLIENTID: '             + env.CLIENTID)
                    System.out.println('- DURATIONDAYS: '         + env.DURATIONDAYS)
                    System.out.println('- CONTAINS: '             + env.CONTAINS)
                    System.out.println('- IPRANGES: '             + env.IPRANGES)

                    def createdOrgs = SfdxCLI.updatePool(ciConfig, jobConfig, env, FileTools.joinPath([env.RELSOURCEDIR, mainProject]), 'DevHub')
                    System.out.println('Number of created pool orgs is: ' + createdOrgs.size())

                    String devHubUserName = ciConfig['orgs']['DevHub']['username']
                    createdOrgs.each { createdOrg ->
                        def scratchOrgUserName = createdOrg['SignupUsername']

                        Output.logLevel2Section('Resolve dependencies for ' + scratchOrgUserName)
                        SfdxCLI.resolveDependencies(ciConfig, jobConfig, env, FileTools.joinPath([env.RELSOURCEDIR, mainProject]), null, null, devHubUserName, scratchOrgUserName, false, false, false, env.DEPLOYPOLLINTERVAL)
                    }
                }

                updateBuildStatus('SUCCESS', null, null)
                notifyUsers('SUCCESS', null, null)
            }
            catch (err) {
                updateBuildStatus('FAILED', err.getMessage(), err)
                notifyUsers('FAILED', err.getMessage(), err)
                error(err.getMessage())
            }
        }

        if ( env.ACTION == 'checkoutpoolmember' ) {
            Output.logLevel1Section('Checkout pool member')

            try {
                Output.logLevel2Section('Checkout source repository')
                checkoutSrc()

                Output.logLevel2Section('Determine projects to build')
                projects = SfdxProject.getProjects(ciConfig, jobConfig, env)
                mainProject = SfdxProject.getMainProject(projects)

                Output.logLevel2Section('Logout from all orgs')
                SfdxCLI.logoutFromAllOrgs(ciConfig, jobConfig, env)

                Output.logLevel2Section('Login into DevHub')
                SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, FileTools.joinPath([env.ABSSOURCEDIR, mainProject]), 'DevHub')

                //Lock all scratch org pool operations
                //The same lock should happen in e.g. checkout job
                if ( true ) { //lock('scratchorgpools') {

                    if ( (null == env.USEDBY) || env.USEDBY.trim().isEmpty() ) {
                        env.USEDBY = CI.getJobRequestor(env)
                    }

                    Output.logLevel2Section('Checkout pool member from pool with:')
                    System.out.println('- SRC_REP_KEY: '          + env.SRC_REP_KEY)
                    System.out.println('- BRANCH: '               + env.BRANCH)
                    System.out.println('- ORGDEFINITIONFILE: '    + env.ORGDEFINITIONFILE)
                    System.out.println('- USERDEFINITIONFILE: '   + env.USERDEFINITIONFILE)
                    System.out.println('- POSTFIX: '              + env.POSTFIX)
                    System.out.println('- USEDBY: '               + env.USEDBY)
                    System.out.println('- PURPOSE: '              + env.PURPOSE)

                    Object checkedOutOrg = SfdxCLI.checkoutPoolMember(ciConfig, jobConfig, env, FileTools.joinPath([env.RELSOURCEDIR, mainProject]), 'DevHub')
                    Output.logSuccess('Successfully checked out scratch org. Information for the org is: ')
                    System.out.println('- Used by:   '            + env.USEDBY)
                    System.out.println('- Login Url: '            + checkedOutOrg.LoginUrl)
                    System.out.println('- User name: '            + checkedOutOrg.SignupUsername)
                    //System.out.println('- Password: '             + checkedOutOrg.Password__c)
                    System.out.println('- Org contains: '         + checkedOutOrg.Contains__c)

                    //TODO: This requires that an email address is used for USEDBY,
                    //but this is never validated.
                    //But how to do that as Salesforce user names are looking like email addresses.
                    String configBranch = getConfigForToBranch(env.BRANCH)
                    if ( ciConfig.containsKey('mail') ) {
                        Mail.notifyPoolOrgUser(ciConfig, jobConfig, env, configBranch, checkedOutOrg.LoginUrl, checkedOutOrg.SignupUsername, checkedOutOrg.Password__c, checkedOutOrg.Contains__c)
                    }
                    if ( ciConfig.containsKey('slack') ) {
                        Slack.notifyPoolOrgUser(ciConfig, jobConfig, env, configBranch, checkedOutOrg.LoginUrl, checkedOutOrg.SignupUsername, checkedOutOrg.Password__c, checkedOutOrg.Contains__c)
                    }
                    if ( ciConfig.containsKey('teams') ) {
                        Teams.notifyPoolOrgUser(ciConfig, jobConfig, env, configBranch, checkedOutOrg.LoginUrl, checkedOutOrg.SignupUsername, checkedOutOrg.Password__c, checkedOutOrg.Contains__c)
                    }
                    if ( ciConfig.containsKey('chatter') ) {
                        Chatter.notifyPoolOrgUser(ciConfig, jobConfig, env, configBranch, checkedOutOrg.LoginUrl, checkedOutOrg.SignupUsername, checkedOutOrg.Password__c, checkedOutOrg.Contains__c)
                    }
                }

                updateBuildStatus('SUCCESS', null, null)
                notifyUsers('SUCCESS', null, null)
            }
            catch (err) {
                updateBuildStatus('FAILED', err.getMessage(), err)
                notifyUsers('FAILED', err.getMessage(), err)
                error(err.getMessage())
            }
        }

        if ( env.ACTION == 'warnforexpiringorgs' ) {
            Output.logLevel1Section('Warn for expirering orgs')
            try {
                Output.logLevel2Section('Logout from all orgs')
                SfdxCLI.logoutFromAllOrgs(ciConfig, jobConfig, env)

                Output.logLevel2Section('Login into DevHub')
                SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, env.ABSSOURCEDIR, 'DevHub')

                Output.logLevel2Section('List org expiries')
                def orgs = SfdxCLI.listOrgExpireries(ciConfig, jobConfig, env, pwd(), 'DevHub', env.DAYS)
                System.out.println('Number of orgs is: ' + orgs.size())

                Output.logLevel2Section('Warn users about expiring orgs')
                orgs.each { org ->
                    Object signupEmail = org['SignupEmail']
                    Output.logWarn("Warn ${signupEmail} because ${org['OrgName']} expires on ${org['ExpirationDate']}. Org information is:")
                    System.out.println('- Org name:   '            + org.OrgName)
                    System.out.println('- Login Url: '             + org.LoginUrl)
                    System.out.println('- User email: '            + org.SignupEmail)
                    System.out.println('- User name: '             + org.SignupUsername)
                    System.out.println('- Expiration date: '       + org.ExpirationDate)
                }
                if ( 0 < orgs.size() ) {
                    if (ciConfig.containsKey('mail')) {
                        Mail.warnForExpiringOrgs(ciConfig, jobConfig, env, orgs)
                    }
                    if (ciConfig.containsKey('slack')) {
                        Slack.warnForExpiringOrgs(ciConfig, jobConfig, env, orgs)
                    }
                    if (ciConfig.containsKey('teams')) {
                        Teams.warnForExpiringOrgs(ciConfig, jobConfig, env, orgs)
                    }
                }

                updateBuildStatus('SUCCESS', null, null)
                notifyUsers('SUCCESS', null, null)
            }
            catch (err) {
                updateBuildStatus('FAILED', err.getMessage(), err)
                notifyUsers('FAILED', err.getMessage(), err)
                error(err.getMessage())
            }
        }
    }
}
