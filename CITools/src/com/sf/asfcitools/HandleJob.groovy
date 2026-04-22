package com.sf.asfcitools

import groovy.time.TimeCategory
import groovy.time.TimeDuration

import java.util.regex.Matcher
import java.util.regex.Pattern

import com.sf.asfcitools.codeanalyzer.CodeAnalyzer
import com.sf.asfcitools.codeanalyzer.CodeAnalyzerExportReport

//Expects the following tools as part of the Docker image:
//  Git
//  NodeJS incl. yarn, typescript and SFDX CLI
//  ASFDXTools linked into SFDX CLI
//  Maven
//  //SonarQube Scanner Latest
//Expects the following environment parameter:
//  *_CONNECTEDAPPCONSUMERKEY
//  *_CONNECTEDAPPCONSUMERSECRET
//  *_CONNECTEDAPPJWTKEYFILE
//  *_INSTALLATIONKEY
//  *_INSTALLATIONKEYS
//  *_ORGSPECMETADATAPASPHRASE
//  *_PASSWORDSECTOKEN
//  *_SLACKACCESSTOKEN
//  ACTION
//  APEXDEBUGLOGPOLLINTERVAL
//  APEXTESTPOLLINTERVAL
//  BRANCH
//  CHECKONLY (used for install release)
//  CI_CRED_TOKEN
//  CI_JOB_NAME
//  CI_JOB_STARTED_AT
//  CI_PROJECT_URL
//  CREATECODECOVERAGE
//  CREATEDETAILEDCOVERAGE
//  DEPENDENCIESTOHANDLE (used for install release)
//  DEPLOYPOLLINTERVAL
//  EXTRACTNEWVIOLATIONS_LASTCOMMIT (for analyze with Code Analyzer, to create a Code Analyzer report containing only new violations, the new commit (optional, default: HEAD))
//  FILTER Deploy filter for install release
//  GITLAB_USER_LOGIN
//  GIT_COMMAND
//  JOB_ID
//  MAILPASSWORD
//  MAVEN_COMMAND
//  NODE_OPTIONS
//  ORG
//  PROJECT_ID
//  PR_ID (used when finishing PR jobs)
//  RELATIVEGRACEPERIOD (for branch deletion, length of period in days on top of RELATIVERESTPERIOD during which warnings are sent that branches will be deleted)
//  RELATIVERESTPERIOD (for branch deletion, length of period in days during which branches are kept as in use)
//  RUNTESTS (replaces TESTSUITES)
//  SENDMAILTO
//  SERVICENOW_CLIENTID
//  SERVICENOW_CLIENTSECRET
//  SERVICENOW_PASSWORD
//  SERVICENOW_USERNAME
//  SFDXCLIFLAGS
//  SFDX_*
//  SFDX_COMMAND
//  SF_*
//  SINGLECLASSCOVERAGEVIOLATION_BASECOMMIT (for validation deployment, to report all classes that have a coverage less than x% (optional, default: not reported))
//  SLACKACCESSTOKEN
//  SONARQUBEACCESSTOKEN
//  SONAR_COMMAND
//  SRC_REP_KEY
//  STEPSTOEXECUTE (used for install release)
//  TAG (used for install release)
//  TESTLEVEL (replaces TESTSUITES)
//  TESTSUITES (outdated, use TESTLEVEL and RUNTESTS)
//  VALIDATEDDEPLOYREQUESTIDS (used for install release)
//  VLOCITY_COMMAND
//Expects the following command line parameter:
//  workspaceDir
//  configDir
class HandleJob {

    /**
     * Run main
     */
    static void main(final String[] args) throws Exception {
        Output.logTitle('HandleJob')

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
                                     'APEXDEBUGLOGPOLLINTERVAL',
                                     'APEXTESTPOLLINTERVAL',
                                     'BRANCH',
                                     'CHECKONLY',
                                     'CI_CRED_TOKEN',
                                     'CI_JOB_NAME',
                                     'CI_JOB_STARTED_AT',
                                     'CI_PROJECT_URL',
                                     'CREATECODECOVERAGE',
                                     'CREATEDETAILEDCOVERAGE',
                                     'DEPENDENCIESTOHANDLE',
                                     'DEPLOYPOLLINTERVAL',
                                     'EXTRACTNEWVIOLATIONS_LASTCOMMIT',
                                     'FILTER',
                                     'GITLAB_USER_LOGIN',
                                     'GIT_COMMAND',
                                     'JOB_ID',
                                     'MAVEN_COMMAND',
                                     'NODE_OPTIONS',
                                     'ORG',
                                     'PROJECT_ID',
                                     'PR_ID',
                                     'RELATIVEGRACEPERIOD',
                                     'RELATIVERESTPERIOD',
                                     'RUNTESTS',
                                     'SENDMAILTO',
                                     'SERVICENOW_CLIENTID',
                                     'SERVICENOW_CLIENTSECRET',
                                     'SERVICENOW_PASSWORD',
                                     'SERVICENOW_USERNAME',
                                     'SFDXCLIFLAGS',
                                     'SFDX_COMMAND',
                                     'SINGLECLASSCOVERAGEVIOLATION_BASECOMMIT',
                                     'SONAR_COMMAND',
                                     'SRC_REP_KEY',
                                     'STEPSTOEXECUTE',
                                     'TAG',
                                     'TESTLEVEL',
                                     'TESTSUITES',
                                     'VALIDATEDDEPLOYREQUESTIDS',
                                     'VLOCITY_COMMAND']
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
        for ( Map.Entry<String, String> entry : systemEnv.entrySet() ) {
            if ( entry.getKey().endsWith('_CONNECTEDAPPCONSUMERKEY') ||
                 entry.getKey().endsWith('_CONNECTEDAPPJWTKEYFILE') ||
                 entry.getKey().endsWith('_CONNECTEDAPPCONSUMERSECRET') ||
                 entry.getKey().endsWith('_ORGSPECMETADATAPASPHRASE') ||
                 entry.getKey().endsWith('_PASSWORDSECTOKEN') ||
                 entry.getKey().endsWith('_SLACKACCESSTOKEN') ||
                 entry.getKey().endsWith('_INSTALLATIONKEY') ||
                 entry.getKey().endsWith('_INSTALLATIONKEYS') ||
                 entry.getKey().equals('SLACKACCESSTOKEN') ||
                 entry.getKey().equals('SONARQUBEACCESSTOKEN') ||
                 entry.getKey().equals('MAILPASSWORD')) {
                if ( (null != entry.getValue()) && (! entry.getValue().trim().isEmpty()) ) {
                    env.put(entry.getKey(), entry.getValue())
                    System.out.println('  ' + entry.getKey() + ': ' + 'XXX')//entry.getValue())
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

        //Convert the legacy TESTSUITES to TESTLEVEL and RUNTESTS
        if ( null != env.get('TESTSUITES') ) {
            System.out.println('Convert legacy TESTSUITES into TESTLEVEL RunTestSuites and RUNTESTS ' + env.get('TESTSUITES'))
            env.put('TESTLEVEL', 'RunTestSuites')
            env.put('RUNTESTS', env.get('TESTSUITES'))
        }

        HandleJob hj = new HandleJob(env)
        hj.runBuild()
    }

    private Map<String, String> env = null
    private Object ciConfig = null
    private Map<String, Object> jobConfig = null

    HandleJob(Map<String, String> env) {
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
    void echoEnvironment() {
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
        System.out.println('APEXDEBUGLOGPOLLINTERVAL: '                           + env.APEXDEBUGLOGPOLLINTERVAL)
        System.out.println('APEXTESTPOLLINTERVAL: '                               + env.APEXTESTPOLLINTERVAL)
        System.out.println('BRANCH: '                                             + env.BRANCH)
        System.out.println('CHECKONLY: '                                          + env.CHECKONLY)
        System.out.println('CI_PROJECT_URL: '                                     + env.CI_PROJECT_URL)
        System.out.println('CREATECODECOVERAGE: '                                 + env.CREATECODECOVERAGE)
        System.out.println('CREATEDETAILEDCOVERAGE: '                             + env.CREATEDETAILEDCOVERAGE)
        System.out.println('DEPENDENCIESTOHANDLE: '                               + env.DEPENDENCIESTOHANDLE)
        System.out.println('DEPLOYPOLLINTERVAL: '                                 + env.DEPLOYPOLLINTERVAL)
        System.out.println('EXTRACTNEWVIOLATIONS_LASTCOMMIT: '                    + env.EXTRACTNEWVIOLATIONS_LASTCOMMIT)
        System.out.println('FILTER: '                                             + env.FILTER)
        System.out.println('GITLAB_USER_LOGIN'                                    + env.GITLAB_USER_LOGIN)
        System.out.println('JOB_ID: '                                             + env.JOB_ID)
        System.out.println('NODE_OPTIONS: '                                       + env.NODE_OPTIONS)
        System.out.println('ORG: '                                                + env.ORG)
        System.out.println('PROJECT_ID: '                                         + env.PROJECT_ID)
        System.out.println('PR_ID: '                                              + env.PR_ID)
        System.out.println('RELATIVEGRACEPERIOD: '                                + env.RELATIVEGRACEPERIOD)
        System.out.println('RELATIVERESTPERIOD: '                                 + env.RELATIVERESTPERIOD)
        System.out.println('RUNTESTS: '                                           + env.RUNTESTS)
        System.out.println('SENDMAILTO: '                                         + env.SENDMAILTO)
        System.out.println('SERVICENOW_CLIENTID: '                                + env.SERVICENOW_CLIENTID)
        System.out.println('SERVICENOW_USERNAME: '                                + env.SERVICENOW_USERNAME)
        System.out.println('SFDXCLIFLAGS: '                                       + env.SFDXCLIFLAGS)
        System.out.println('SINGLECLASSCOVERAGEVIOLATION_BASECOMMIT: '            + env.SINGLECLASSCOVERAGEVIOLATION_BASECOMMIT)
        System.out.println('SRC_REP_KEY: '                                        + env.SRC_REP_KEY)
        System.out.println('STEPSTOEXECUTE: '                                     + env.STEPSTOEXECUTE)
        System.out.println('TAG: '                                                + env.TAG)
        System.out.println('TESTLEVEL: '                                          + env.TESTLEVEL)
        System.out.println('VALIDATEDDEPLOYREQUESTIDS: '                          + env.VALIDATEDDEPLOYREQUESTIDS)
    }

    /**
     * Loads the ciconfig file
     */
    Object loadCIConfig() {
        ciConfig = CI.loadCIConfig(FileTools.joinPath([env.CONFIGDIR, 'ciconfig.json']))
        return ciConfig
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
    Map<String, Object> defineJobConfig() {
        jobConfig = [:]
        jobConfig['GIT_COMMAND'] = env.GIT_COMMAND

        jobConfig['SFDX_COMMAND'] = env.SFDX_COMMAND

        //jobConfig['SONAR_COMMAND'] = env.SONAR_COMMAND

        jobConfig['GROOVY_COMMAND'] = 'groovy'

        jobConfig['MAVEN_COMMAND'] = env.MAVEN_COMMAND

        jobConfig['VLOCITY_COMMAND'] = env.VLOCITY_COMMAND

        jobConfig['SFDXCLIFLAGS'] = ''
        if ( ( null != env.SFDXCLIFLAGS ) && ( ! env.SFDXCLIFLAGS.trim().isEmpty() ) ) {
            jobConfig['SFDXCLIFLAGS'] = env.SFDXCLIFLAGS.trim()
        }

        Date jobStartTime = CI.getDateFromString(env.CI_JOB_STARTED_AT)
        jobConfig['STARTED_AT'] = jobStartTime
        String jobStartTimeStr = jobStartTime.format('yyyy-MM-dd HH:mm:ss', TimeZone.getTimeZone('UTC'))
        jobConfig['STARTED_AT_STRING'] = jobStartTimeStr

        String configBranch = getConfigForToBranch(env.BRANCH)
        String repKey = getRepositoryKey()
        String org = null
        if ( (null != env.ORG) && (!env.ORG.trim().isEmpty()) ) {
            org = env.ORG
        }
        else
        if ( (null != repKey) && (null != configBranch) && (null != ciConfig['repkeys'][repKey]['branches'][configBranch]) ){
            org = ciConfig['repkeys'][repKey]['branches'][configBranch]['sfdc']['org']
        }
        jobConfig['ORG'] = org

        jobConfig['PROJECT_URL'] = env.CI_PROJECT_URL

        String repository = null
        if (ciConfig['repkeys'][repKey] instanceof Map) {
            if (ciConfig['repkeys'][repKey].containsKey('srcrep')) {
                repository = ciConfig['repkeys'][repKey]['srcrep']
            }
            else
            if (ciConfig['repkeys'][repKey].containsKey('releaserep')) {
                repository = ciConfig['repkeys'][repKey]['releaserep']
            }
        }
        else {
            repository = ciConfig['repkeys'][repKey]
        }
        jobConfig['REPOSITORY_NAME'] = repository
        jobConfig['REPOSITORY_URL'] = CI.getUIRepositoryUrl(ciConfig, repository)

        String branch = getBranch()
        if ( null != branch ) {
            jobConfig['BRANCH_NAME'] = branch
            if ( ('backup' != env.ACTION) && ('warnforexpiringorgs' != env.ACTION) ) {
                jobConfig['BRANCH_URL'] = CI.getUIRepositoryBranchUrl(ciConfig, repository, branch)
            }
        }

        if ( null != repository ) {
            String repositoryName = repository.substring(repository.lastIndexOf('/') + 1)
            String containerId = CI.getContainerId(ciConfig, jobConfig, env, repositoryName)

            if ((null != env.TAG)) {
                String tag = env.TAG
                if (tag.isEmpty()) {
                    tag = 'HEAD'
                }
                jobConfig['TAG_LABEL'] = CI.getCommitLabelForRef(ciConfig, jobConfig, env, containerId, tag)
            }
        }
        String srcRepository = ciConfig['repkeys'][env.SRC_REP_KEY]['srcrep']
        jobConfig['JOB_URL'] = CI.getUIJobUrl(ciConfig, env, srcRepository)

        return jobConfig
    }

    //Echos job config
    void echoJobConfig() {
        System.out.println('Git Command: ' + jobConfig['GIT_COMMAND'])

        System.out.println('Sfdx Command: ' + jobConfig['SFDX_COMMAND'])

        //System.out.println('SONAR_COMMAND: ' + jobConfig['SONAR_COMMAND'])

        System.out.println('Groovy Command: ' + jobConfig['GROOVY_COMMAND'])

        System.out.println('MAVEN Command: ' + jobConfig['MAVEN_COMMAND'])

        System.out.println('Vlocity Command: ' + jobConfig['VLOCITY_COMMAND'])

        System.out.println('SFDXCLIFLAGS: ' + jobConfig['SFDXCLIFLAGS'])

        System.out.println('SFDX plugin versions: ')
        ExecuteCommand.execCommand(pwd(), [jobConfig['SFDX_COMMAND'], 'plugins'], this.env)

        //if (ExecuteCommand.isUnix()) {
        //    ExecuteCommand.execCommand(pwd(), ['which', 'vlocity'], this.env)
        //}

        //System.out.println('Chromium version (this version must match to the used Chrome web driver): ')
        //try {
        //    ExecuteCommand.execCommand(pwd(), ['chromium', '--product-version'], this.env)
        //}
        //catch(ex) {
        //    //Do nothing if Chromium is not found, maybe there are no regression tests.
        //    System.out.println('Warning: Chromium not found or does not work. Regression test might not work. Details are: ' + ex)
        //}

        System.out.println('ORG: ' + jobConfig['ORG'])
        System.out.println('PROJECT_URL: ' + jobConfig['PROJECT_URL'])
        System.out.println('REPOSITORY_URL: ' + jobConfig['REPOSITORY_URL'])
        System.out.println('BRANCH_URL:' + jobConfig['BRANCH_URL'])
        System.out.println('JOB_URL:' + jobConfig['JOB_URL'])
    }

    /**
     * Returns the to branch to use when accessing Jenkins config
     * The branch is the normal PR to branch, except if the PR is for a release or hotfix.
     * Release- and hotfix branches have a detailed release or hotfix number in the branch name,
     * and rather than using these detailed names the configuration used only 'release' resp. 'hotfix'.
     * @param branch
     */
    String getConfigForToBranch(String branch) {
        String configBranch = branch
        if ( null != branch ) {
            if (branch.startsWith('bp-to-')) {
                Matcher matcher = branch =~ /^(bp-to-.*?)\/.*?$/
                if (true == matcher.find()) {
                    configBranch = matcher.group(1)
                }
            }
            else
            if ( branch.startsWith('release/' ) ) {
                configBranch = 'release'
            }
            else
            if ( branch.startsWith('hotfix/' ) ) {
                configBranch = 'hotfix'
            }
        }
        return configBranch
    }

    /**
     * Returns the repository key
     * @param branch
     */
    private String getRepositoryKey() {
        String repKey = env.SRC_REP_KEY
        if ('backup' == env.ACTION) {
            repKey = 'backuprep'
        }
        else
        if ('install' == env.ACTION) {
            repKey = 'release'
        }
        return repKey
    }

    /**
     * Returns the branch
     * @return
     */
    private String getBranch() {
        String branch = env.BRANCH
        if ( 'backup' == env.ACTION ) {
            branch = CI.getBackupBranchName(env.ORG)
        }
        else
        if ( 'warnforexpiringorgs' == env.ACTION ) {
            branch = null
        }
        return branch
    }

    /**
     * Updates the build status
     * @param state the new job state for the job (INPROGRESS, FAILED, SUCCESS)
     * @param message optional message to attach to the current build
     * @param error optional error object
     */
    private void updateBuildStatus(String state, String message, Object error) {
        String configBranch = getConfigForToBranch(env.BRANCH)
        String repKey = getRepositoryKey()

        Date currentTime = new Date()
        jobConfig['CURRENT_TIME'] = currentTime
        String currentTimeStr = currentTime.format('yyyy-MM-dd HH:mm:ss', TimeZone.getTimeZone('UTC'))
        jobConfig['CURRENT_TIME_STRING'] = currentTimeStr

        CI.updateBuildStatus(ciConfig, jobConfig, env, repKey, configBranch, state, message, error)
    }

    /**
     * Notify users about job result
     * @param state
     * @param message optional message to attach to the current build
     * @param error
     */
    private notifyUsers(String state, String message, Object error) {
        String configBranch = getConfigForToBranch(env.BRANCH)
        String repKey = getRepositoryKey()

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

        if ( ciConfig.containsKey('alm') ) {
            CI.handleJobEvent(ciConfig, jobConfig, env, repKey, configBranch, env.ACTION, state, message, error)
        }
        if ( ciConfig.containsKey('servicenow') ) {
            ServiceNow.handleJobEvent(ciConfig, jobConfig, env, repKey, configBranch, env.ACTION, state, message, error)
        }
    }

    /**
     * Checks out the source repository
     */
    private void checkoutSrc() {
        CI.checkoutSrcRepository(ciConfig, jobConfig, env)
    }

    /**
     * Checks out the pmd repository.
     * The rules are still used by Code Analyzer.
     */
    private void checkoutPmdRules() {

        String baseDirName = FileTools.joinPath([env.ABSTEMPDIR, 'pmdrules'])
        File baseDir = new File(baseDirName)

        if ( baseDir.exists()) {
            System.out.println('Delete old pmd rep folder ' + baseDirName)
            baseDir.deleteDir()
        }
        System.out.println('Create new pmd rep folder ' + baseDirName)
        baseDir.mkdirs()

        String repBranch = (null != ciConfig['pmd']['branch']) ? ciConfig['pmd']['branch'] : 'master'
        Git.checkout(ciConfig, jobConfig, env, baseDirName, (String)ciConfig['pmd']['repository'], repBranch)
    }

    /**
     * Checks out the backup repository
     */
    private void checkoutBackup() {
        CI.checkoutBackupRepository(ciConfig, jobConfig, env)
    }

    /**
     * Checks out the release repository
     */
    void checkoutRelease() {
        CI.checkoutReleaseRepository(ciConfig, jobConfig, env)
    }

    /**
     * Sparce-checks out the source repository
     * @return the location of the SFDX project inside the sparse-checkout out repository
     */
    private String checkoutSrcSparse() {

        String baseDirName = CI.getReleaseRepositoryPath(env)
        Object releaseDescriptor = Release.getReleaseDescriptor(ciConfig, jobConfig, env, baseDirName)

        List<Object> dependencies = Release.getDependenciesForOrg(ciConfig, jobConfig, env, releaseDescriptor, env.ORG)
        if ( (null == dependencies) || (0 == dependencies.size()) ) {
            throw new RuntimeException('No dependency to handle for org ' + env.ORG + '. ALL dependencies are not supported when getting org-specific information files from last dependency.')
        }
        Object lastDependency = dependencies.get(dependencies.size() - 1)

        String projectName = lastDependency.get('project')
        if ( (null == projectName) || projectName.trim().isEmpty()) {
            //throw new RuntimeException('Last dependency to handle for org ' + env.ORG +' is not a source package (happy soup) with a project name')
            Output.logWarn('Last dependency to handle for org ' + env.ORG +' is not a source package (happy soup) with a project name. Cannot take org-specific files from that dependency. Assume they exist in the release repository.')
            return null
        }

        String sparseBaseDirName = FileTools.joinPath([env.ABSTEMPDIR, 'repos-sparse', projectName.toLowerCase()])
        String repositoryUrl = ciConfig['repkeys']['release']['srcurlpatterns']
        repositoryUrl = repositoryUrl.replaceAll('%PROJECTNAME%', projectName).replaceAll('%PROJECTNAME_LOWER%', projectName.toLowerCase())
        String tag = lastDependency.get('tag')
        Git.checkoutSrcSparse(ciConfig, jobConfig, env, sparseBaseDirName, repositoryUrl , projectName, tag)

        return FileTools.joinPath([sparseBaseDirName, projectName])
    }

    /**
     * Adds files and commits and pushes them
     */
    private void commitAndPushBackup() {
        String baseDirName = CI.getBackupRepositoryPath(env)
        String repository = (String)ciConfig['repkeys']['backuprep']
        String branch = CI.getBackupBranchName(env.ORG)
        Git.commitAndPushIfChanged(ciConfig, jobConfig, env, baseDirName, repository, branch, 'Automated backup')
    }

    /**
     * Installs a release
     * @param baseDir
     * @param configDir
     * @param org
     * @param checkOnly
     * @param filter
     * @param stepsToExecute
     * @param dependenciesToHandle
     * @param validatedDeployRequestIds
     * @param testLevel
     * @param pollInterval
     * @param runTests
     */
    private void installRelease(String baseDir, String configDir, String org, String checkOnly, String filter, String stepsToExecute, String dependenciesToHandle, String validatedDeployRequestIds, String testLevel, String runTests, String pollInterval) {
        if ( ( null != validatedDeployRequestIds ) && ( ! validatedDeployRequestIds.trim().isEmpty() ) ) {
            System.out.println('Use validation deploy Ids: ' + validatedDeployRequestIds)
        }
        String devHub = ( null != ciConfig['orgs']['DevHub']) ? 'DevHub' : null
        System.out.println('This project ' + ((null != devHub) ? 'uses a DevHub' : 'does not use a DevHub. Dependencies to packages are not supported'))
        List<String> resultingIds = null
        try {
            resultingIds = SfdxCLI.installRelease(ciConfig, jobConfig, env, baseDir, configDir, devHub, org, checkOnly, filter, stepsToExecute, dependenciesToHandle, validatedDeployRequestIds, testLevel, runTests, pollInterval)
        }
        finally {
            //def base = FileTools.joinPath([CI.getReleaseRepositoryPath(env), 'temp', 'projects')]
            //zip(zipFile: 'InstallPackage.zip',
            //    dir: base)
            //The following might make security-related information available
            //on the job at the Jenkins master!
            //archiveArtifacts( allowEmptyArchive: true,
            //                  artifacts: 'InstallPackage.zip')

            if ( null != resultingIds ) {
                def getLinkClosure = { org_, name ->
                    return SfdxCLI.getUIDeployLink(ciConfig, jobConfig, env, org_, name)
                }
                String key
                if ((null != checkOnly) && (!checkOnly.trim().isEmpty()) && ('true' == checkOnly.toLowerCase())) {
                    key = 'VALIDATEDDEPLOYMENTS'
                }
                else {
                    key = 'DEPLOYMENTS'
                }
                Notifications.addOrgLinksNotificationToJobConfig(ciConfig, jobConfig, env, key, resultingIds, getLinkClosure, org)
            }

            String tempDir = FileTools.joinPath([baseDir, 'temp'])
            Notifications.addArtifactsNotificationToJobConfig(ciConfig, jobConfig, env, env.ABSTEMPDIR, tempDir, 'apextestresults-*.txt')
            Notifications.addArtifactsNotificationToJobConfig(ciConfig, jobConfig, env, env.ABSTEMPDIR, tempDir, 'coverage-*.txt')

            createMultipleSingleClassCoverageViolations(tempDir)

            Notifications.addTestResultsNotificationToJobConfig(ciConfig, jobConfig, env, 'TESTRESULTS', tempDir, 'apextestresults-*.json')
        }
    }

    /**
     * Resolves dependencies in a scratch org
     * @param baseDir
     * @param mainProject
     * @param devHubUserName
     * @param targetUserName
     * @param deployCompInOtherRep
     * @param deployCompInSameRep
     * @param deployCompInSameProject
     */
    private void resolveDependencies(String baseDir, String mainProject, String devHubUserName, String targetUserName, boolean deployCompInOtherRep, boolean deployCompInSameRep, boolean deployCompInSameProject) {
        SfdxCLI.resolveDependencies(ciConfig, jobConfig, env, baseDir, null, null, devHubUserName, targetUserName, true, true, true, env.DEPLOYPOLLINTERVAL)
    }

    /**
     * Runs static code analysis for package directories
     * @param mainProject
     * @param baseDir
     * @param runDir
     * @param analyzeDirs
     * @param scanLevel
     * @param handleNewViolations null to take the value from configuration file
     */
    def runStaticCodeAnalysis(String mainProject, String baseDir, String runDir, List<String> analyzeDirs, String scanLevel, Boolean handleNewViolations = null) {
        //First generate the configuration file
        String pmdCustomDir = FileTools.joinPath([env.ABSTEMPDIR, 'pmdrules'])
        String templatePath = FileTools.joinPath([baseDir, 'code-analyzer.yml'])
        String tempToFilePath = FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer-temp.yml'])
        String toFilePath = FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer.yml'])

        CodeAnalyzer.updateClassPathAndRuleSetsInConfigFile(ciConfig, jobConfig, env, baseDir, pmdCustomDir, templatePath, tempToFilePath)
        CodeAnalyzer.updateTagsInConfigFile(ciConfig, jobConfig, env, baseDir, runDir, scanLevel, tempToFilePath, toFilePath, analyzeDirs)
        //The sf code-analyzer config command sometimes corrupts the rule entries:
        //- Sometimes the absolute path is replaced with a wrong relative path
        //- Sometimes strange characters are inserted so the result looks like:
        //custom_rulesets: # Modified from: []
        //    - C:\Projects\...\temp\pmdrules\rulesets\apex\common-apex.xml
        //    - >-
        //      C:\Projects\...\temp\pmdrules\rulesets\visualforce\common-visualforce.xml
        //    - C:\Projects\...\temp\pmdrules\rulesets\xml\common-xml.xml
        //To fix this, insert correct values again
        //CodeAnalyzer.updateClassPathAndRuleSetsInConfigFile(ciConfig, jobConfig, env, baseDir, pmdCustomDir, toFilePath, toFilePath)
        File tempToFile = new File(tempToFilePath)
        if ( tempToFile.exists() ) {
            tempToFile.delete()
        }
        CodeAnalyzer.printRules(ciConfig, jobConfig, env, baseDir, runDir, scanLevel, toFilePath, analyzeDirs)

        String codeAnalyzerMessage = null
        try {
            //If ciconfig specifies a severity threshold,
            //the analyze will fail with violations depending on the threshold
            //If there is no severity threshold, the analyze will not fail.
            CodeAnalyzer.analyze(ciConfig, jobConfig, env, baseDir, runDir, scanLevel, toFilePath, analyzeDirs)
        }
        finally {
            if (new File(FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer.json'])).exists()) {
                Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'code-analyzer.json')

                //Create a CodeClimate report, which is not supported by Code Analyzer.
                //The CodeClimate report might be uploaded into the CI application.
                String reportFilePath = FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer.json'])
                String exportReportBaseFilePath = FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer'])
                CodeAnalyzerExportReport exportReport = new CodeAnalyzerExportReport(mainProject, reportFilePath, exportReportBaseFilePath, 'codeclimate')

                //There are no violations that have a higher severity than the configured severity threshold,
                //or the severity threshold has not been specified.
                //Check if there are violations, and return a warning if so.
                String highestSeverityName = exportReport.getHighestSeverityName()
                int numberViolations = exportReport.getCountViolationsWithSeverityNames(['Critical', 'High', 'Moderate', 'Low'])
                if ( 0 < numberViolations ) {
                    codeAnalyzerMessage = "Warning: Code Analyzer found ${numberViolations} violations! The highest severity is ${highestSeverityName}. For details check the Code Analyzer report files."
                }
                else {
                    Output.logSuccess('Code Analyzer did not find violations. For details check the Code Analyzer report files.')
                }

                Notifications.addCodeAnalyserResultsNotificationToJobConfig(ciConfig, jobConfig, env, 'CODEANALYZERRESULTS', exportReport.getCountViolationsBySeverityNames())
            }
            if (new File(FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer.csv'])).exists()) {
                Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'code-analyzer.csv')
            }
            if (new File(FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer.html'])).exists()) {
                Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'code-analyzer.html')
            }
        }

        if ( null == handleNewViolations ) {
            if ((null != ciConfig['codeanalyzer']) && (null != ciConfig['codeanalyzer']['handlenewviolations']) && (true == ciConfig['codeanalyzer']['handlenewviolations'])) {
                handleNewViolations = true
            }
            else {
                handleNewViolations = false
            }
        }

        if ( false == handleNewViolations ) {
            if ( null != codeAnalyzerMessage ) {
                Output.logWarn(codeAnalyzerMessage)
                //Attach a possible Code Analyzer violations warning message only when no new violations should be handled
                if ( null == jobConfig['SUCCESSWARNING'] ) {
                    jobConfig['SUCCESSWARNING'] = codeAnalyzerMessage
                }
                else {
                    jobConfig['SUCCESSWARNING'] += '; ' + codeAnalyzerMessage
                }
            }
        }
        else {
            //Extract new violations.
            //This can happen only if the severity threshold has not been set, because otherwise the Code Analyzer
            //would fail earlier.
            //Copy the json report from base, and store it into the temp directory.
            String baseProjectId = ciConfig['codeanalyzer']['baseprojectid']
            String baseJobId = ciConfig['codeanalyzer']['basejobid']
            String baseArtifactPath = ciConfig['codeanalyzer']['baseartifactpath']
            String targetFileName = FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer_base.json'])
            CI.retrieveArtifact(ciConfig, jobConfig, env, baseProjectId, baseJobId, baseArtifactPath, targetFileName)

            //Now extract violations that appear in current report, but not in base
            String newViolationsCommit = 'HEAD'
            if ( (null != env.EXTRACTNEWVIOLATIONS_LASTCOMMIT) && (! env.EXTRACTNEWVIOLATIONS_LASTCOMMIT.trim().isEmpty()) ) {
                newViolationsCommit = env.EXTRACTNEWVIOLATIONS_LASTCOMMIT
            }
            try {
                //If severity threshold has been set, Code Analyzer will fail with new violations of that severity or higher.
                //If it has not been set, Code Analyzer will not fail here.
                String baseCommit = (null != ciConfig['codeanalyzer']) ? ciConfig['codeanalyzer']['basecommit'] : 'HEAD^'
                CodeAnalyzer.extractNew(ciConfig,
                                        jobConfig,
                                        env,
                                        baseDir,
                                        runDir,
                                        scanLevel,
                                        FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer_base.json']),
                                        mainProject,
                                        FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer']),
                                        mainProject,
                                        FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer_new']),
                                        "${baseCommit}..${newViolationsCommit}",
                                        'csv,html,json')
            }
            finally {
                if (new File(FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer_new.json'])).exists()) {
                    Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'code-analyzer_new.json')

                    String reportFilePath = FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer_new.json'])
                    //CodeAnalyzerExportReport exportReport = new CodeAnalyzerExportReport(reportFilePath)
                    String exportReportBaseFilePath = FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer'])
                    CodeAnalyzerExportReport exportReport = new CodeAnalyzerExportReport(mainProject, reportFilePath, exportReportBaseFilePath, 'codeclimate')

                    String severityName = exportReport.getHighestSeverityName()
                    int numberViolations = exportReport.getCountViolationsWithSeverityNames(['Critical', 'High', 'Moderate', 'Low'])
                    if ( 0 < numberViolations ) {
                        codeAnalyzerMessage = "Warning: Code Analyzer found ${numberViolations} violations! The highest severity is ${severityName}. For details check the Code Analyzer report files."
                    }
                    else {
                        codeAnalyzerMessage = null
                        Output.logSuccess('Code Analyzer did not find violations. For details check the Code Analyzer report files.')
                    }

                    Notifications.addCodeAnalyserResultsNotificationToJobConfig(ciConfig, jobConfig, env, 'CODEANALYZERNEWRESULTS', exportReport.getCountViolationsBySeverityNames())
                }
                if (new File(FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer_new.csv'])).exists()) {
                    Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'code-analyzer_new.csv')
                }
                if (new File(FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer_new.html'])).exists()) {
                    Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'code-analyzer_new.html')
                }
            }

            if ( null != codeAnalyzerMessage ) {
                Output.logWarn(codeAnalyzerMessage)
                //Attach a possible Code Analyzer new violations warning message
                if ( null == jobConfig['SUCCESSWARNING'] ) {
                    jobConfig['SUCCESSWARNING'] = codeAnalyzerMessage
                }
                else {
                    jobConfig['SUCCESSWARNING'] += '; ' + codeAnalyzerMessage
                }
            }
        }
    }

    /**
     * Creates a report containing all Apex classes with a test coverage lower than a specific coverage.
     * The report is created by adjusting existing full reports.
     * @param baseDir
     * @param coverageFileBaseName
     * @param violatedCoverageReportFileBaseName
     * @return number of violations
     */
    private Integer createSingleClassCoverageViolations(String baseDir, String coverageFileBaseName, String violatedCoverageReportFileBaseName) {
        if ( null != ciConfig['apex']['singleclass_coverageminimum'] ) {
            Integer singleClassCoverageMin = ciConfig['apex']['singleclass_coverageminimum']
            List<String> changedClassNames = null
            if ((null != env.SINGLECLASSCOVERAGEVIOLATION_BASECOMMIT) && (!env.SINGLECLASSCOVERAGEVIOLATION_BASECOMMIT.trim().isEmpty())) {
                Map<String, String> fileNames = Git.getModifiedFiles(ciConfig, jobConfig, env, baseDir, env.SINGLECLASSCOVERAGEVIOLATION_BASECOMMIT)

                //Find out the file names to handle
                //Deleted files are not covered.
                changedClassNames = []
                for (fileName_ in fileNames) {
                    String fileName = fileName_.key.replace('\\', '/')
                    String changeType = fileName_.value
                    if ('D' != changeType) {
                        //TODO: But what happens with flows?
                        if (fileName.contains('/classes/') && fileName.endsWith('.cls')) {
                            String className = fileName.substring(fileName.lastIndexOf('/') + 1)
                            className = className.replace('.cls', '')
                            changedClassNames.add(className)
                        }
                    }
                }
            }
            Integer violationsCount = SfdxCLI.createSingleClassCoverageViolations(ciConfig, jobConfig, env, coverageFileBaseName, violatedCoverageReportFileBaseName, singleClassCoverageMin, changedClassNames)
            return violationsCount
        }
        return null
    }

    /**
     * Creates multiple reports containing all Apex classes with a test coverage lower than a specific coverage.
     * It is used when installing a release, where multiple violations reports might exist.
     * The report is created by adjusting existing full reports.
     * @param baseDir
     * @param coverageFileBaseName
     * @param violatedCoverageReportFileBaseName
     */
    void createMultipleSingleClassCoverageViolations(String baseDir) {
        if (null != ciConfig['apex']['singleclass_coverageminimum']) {
            //Find coverage files and add add coverage information
            String pattern = 'coverage-*.json'.replaceAll(/\./, '\\.').replaceAll(/\*/, '.*').replaceAll(/\$/, '\\$')
            List<String> coverageFiles = new ArrayList<String>()
            new File(baseDir).eachFile() { file ->
                if (file.getName().matches(pattern)) {
                    coverageFiles.push(file.getName())
                }
            }

            //For each found coverage file, find the coverage violations
            //coverage-<org>-<project>-force-app.json
            coverageFiles.forEach(coverageFileName -> {
                //Should end in .../coverage-<org>-<project>-force-app (without extension)
                String coverageFileBaseName = coverageFileName.replace('.json', '')
                coverageFileBaseName = FileTools.joinPath([baseDir, coverageFileBaseName])
                String singleClassCoverageViolationsReportFileBaseName = coverageFileBaseName.replace('coverage-', 'coverage-violations-')
                Integer violationsCount = createSingleClassCoverageViolations(baseDir, coverageFileBaseName, singleClassCoverageViolationsReportFileBaseName)

                if ( null != violationsCount ) {
                    //Should end in coverage-<org>-<project>-force-app
                    String coverageName = coverageFileName.replace('.json', '')
                    Notifications.addSingleClassCoverageViolationsToJobConfig(ciConfig, jobConfig, env, 'SINGLECLASS_COVERAGEVIOLATIONS', coverageName, violationsCount)
                }
            })
        }
    }

    /**
     * Execute tests and update notifications in case of success and errors.
     * @param baseDir
     * @param org
     * @param apiVersion
     * @param apexTestLogFile
     * @param getLinkClosure
     * @param orgToLink
     * @param coverageFileBaseName
     * @param singleClassCoverageViolationsReportFileBaseName
     */
    void executeApexTests(String baseDir, String org, String apiVersion, String apexTestLogFile, getLinkClosure, String orgToLink, String coverageFileBaseName, String singleClassCoverageViolationsReportFileBaseName) {
        List<String> testRunIds = null
        try {
            testRunIds = SfdxCLI.runApexTests(ciConfig, jobConfig, env, baseDir, org, apiVersion, env.TESTLEVEL, env.RUNTESTS, env.CREATECODECOVERAGE, env.CREATEDETAILEDCOVERAGE, env.APEXTESTPOLLINTERVAL, env.APEXDEBUGLOGPOLLINTERVAL, apexTestLogFile)
        }
        finally {
            Notifications.addOrgLinksNotificationToJobConfig(ciConfig, jobConfig, env, 'TESTRUNS', testRunIds, getLinkClosure, orgToLink)

            if (new File(FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'apextests.txt'])).exists()) {
                Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'apextests.txt')
            }
            if (new File(FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'junit.xml'])).exists()) {
                Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'junit.xml')
            }
            if (new File(FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'coverage.txt'])).exists()) {
                Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'coverage.txt')
            }

            Integer violationsCount = createSingleClassCoverageViolations(baseDir, coverageFileBaseName, singleClassCoverageViolationsReportFileBaseName)
            if ( null != violationsCount ) {
                Notifications.addSingleClassCoverageViolationsToJobConfig(ciConfig, jobConfig, env, 'SINGLECLASS_COVERAGEVIOLATIONS', 'coverage', violationsCount)
            }

            String baseDir2 = FileTools.joinPath([env.ABSSOURCEDIR, 'temp'])
            Notifications.addTestResultsNotificationToJobConfig(ciConfig, jobConfig, env, 'TESTRESULTS', baseDir2, 'apextestresults.json')
        }
    }

    /**
     * Create additional pull requests.
     * A next PR is e.g. one to integrate a hotfix change to the main branch and Production org.
     * A backwards PR is e.g. one to integrate a hotfix change to the develop branch and integration org.
     * @param mainProject
     * @param prTitle
     * @param prDescription
     * @param author
     * @param sourceBranch
     * @param targetBranch
     * @param mergeCommit
     */
    void createPullRequests(String mainProject, String prTitle, String prDescription, String author, String sourceBranch, String targetBranch, String mergeCommit) {
        Output.logLevel2Section("Create feature branches, cherry-pick ${mergeCommit} and create forward and backward PRs")

        String configBranch = getConfigForToBranch(targetBranch)

        //Get the list of all branches to handle
        List<String> backwardPRBranches = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['backwardpullrequestbranches']
        List<String> nextPRBranches = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['nextpullrequestbranches']
        List<String> prBranches = new ArrayList<>()
        if ( null != backwardPRBranches) {
            prBranches.addAll(backwardPRBranches)
        }
        if ( null != nextPRBranches) {
            prBranches.addAll(nextPRBranches)
        }
        Output.logDebug("Create PRs for the following branches: ${prBranches.toString()}")
        if ( !prBranches.isEmpty() ) {
            //Find the already handled branches.
            //This can be detected from the pull request title.
            //All branches listed as orig-to, to and back-to, as well
            //as the current source branch are already handled.
            //The current source branch is required for backward merges in case
            //multiple stream-specific develop branches exist.
            //be added to avoid that the change goes back to the same branch again.
            Pattern handledPattern = Pattern.compile('--(?:(?:orig-to)|(?:to)|(?:back-to)):([0-9a-zA-Z_\\/-]+)')
            Matcher handledMatcher = prTitle =~ handledPattern
            List<String> handledBranches = new ArrayList<>()
            while (true == handledMatcher.find()) {
                String handledBranch = handledMatcher.group(1)
                handledBranches.add(handledBranch)
            }
            handledBranches.add(sourceBranch)
            Output.logDebug("The PR already handled the following branches: ${handledBranches.toString()}")

            prBranches.forEach(prBranch -> {
                //Check if the branch was not already handled
                if ( ! handledBranches.contains(prBranch)) {
                    String featureBranchName = sourceBranch + '--to-' + prBranch.replaceAll('/', '-')
                    Output.logLevel3Section("Create feature branch ${featureBranchName}")
                    String repository = env.SRC_REP_KEY
                    if (null == CI.getBranch(ciConfig, jobConfig, env, repository, featureBranchName)) {
                        CI.createBranch(ciConfig, jobConfig, env, repository, prBranch, featureBranchName)
                        Output.logSuccess("Branch ${featureBranchName} created starting from ${prBranch}")
                    }
                    else {
                        Output.logWarn("Warning: A branch with name ${featureBranchName} already exists. This branch will be re-used.")
                    }

                    Output.logLevel3Section("Cherry-pick ${mergeCommit} into ${featureBranchName}")
                    boolean merged = false
                    if (null != CI.cherryPick(ciConfig, jobConfig, env, mergeCommit, featureBranchName)) {
                        Output.logSuccess("Cherry-picked ${mergeCommit} into ${featureBranchName}")
                        merged = true
                    }
                    else {
                        Output.logWarn("Warning: The commit ${mergeCommit} could not be merged into branch ${featureBranchName}. Maybe there is a conflict. Please merge by yourself and resolve the problems.")
                    }

                    Output.logLevel3Section("Create PR from feature branch ${featureBranchName} to ${prBranch}")
                    String targetPRId = CI.searchForPR(ciConfig, jobConfig, env, featureBranchName, prBranch)
                    Object sourcePR = CI.getPR(ciConfig, jobConfig, env, env.PR_ID)

                    String targetPRTitle = prTitle
                    //Add the target branch used for the first (orig) pull request to the PR title
                    //All later next or backward pull requests have to use the same branch as orig.
                    if (-1 == targetPRTitle.indexOf('--orig-to:')) {
                        targetPRTitle = targetPRTitle + ' --orig-to:' + targetBranch
                    }
                    if (!backwardPRBranches.contains(prBranch)) {
                        targetPRTitle += ' --to:' + prBranch
                    }
                    else {
                        targetPRTitle += ' --back-to:' + prBranch
                    }

                    Boolean draft = (!merged)
                    if (null == targetPRId) {
                        targetPRId = CI.createPR(ciConfig, jobConfig, env, targetPRTitle, prDescription, featureBranchName, prBranch, author, draft, sourcePR)
                        Output.logSuccess("Created PR with title '${targetPRTitle}' (draft: ${draft}) from ${featureBranchName} to ${prBranch} using author ${author}. PR Id is ${targetPRId}")
                    }
                    else {
                        Output.logWarn("Warning: There is already a pull request for source branch ${featureBranchName} and target branch ${prBranch} with id ${targetPRId}. This PR will be re-used.")
                        if (draft) {
                            CI.convertPRToDraft(ciConfig, jobConfig, env, targetPRId, sourcePR)
                        }
                        Output.logSuccess("Updated PR with title '${targetPRTitle}' (draft: ${draft}) from ${featureBranchName} to ${prBranch} using author ${author}. PR Id is ${targetPRId}")
                    }

                    String targetPRUrl = CI.getUIPRUrl(ciConfig, env, ciConfig['repkeys'][repository]['srcrep'], targetPRId)
                    String sourcePRUrl = CI.getUIPRUrl(ciConfig, env, ciConfig['repkeys'][repository]['srcrep'], env.PR_ID)
                    
                    //Link the original pull request and the new pull request together
                    Output.logLevel3Section("Link PR ${env.PR_ID} from and to ${targetPRId}")
                    String sourcePRComment = "See also PR [${targetPRId}](${targetPRUrl})"
                    CI.addPullRequestComment(ciConfig, jobConfig, env, env.PR_ID, sourcePRComment)
                    String targetPRComment = "See also PR [${env.PR_ID}](${sourcePRUrl})"
                    CI.addPullRequestComment(ciConfig, jobConfig, env, targetPRId, targetPRComment)

                    //Add a comment whether the merge commit has already been cherry-picked or not
                    String mergeComment = (merged) ? "Commit ${mergeCommit} has been cherry-picked into branch ${featureBranchName}" : "The commit ${mergeCommit} could not cherry-picked into branch ${featureBranchName}. Please do it manually and resolve possible merge conflicts and other errors."
                    CI.addPullRequestComment(ciConfig, jobConfig, env, targetPRId, mergeComment)
                }
                else {
                    Output.logDebug("The branch ${prBranch} was already handled.")
                }
            })
        }
    }

    /**
     * Create back promotion PRs
     * A backwards PR is e.g. one to integrate a hotfix change to the develop branch and integration org.
     * A back-promotion provides this change e.g. to the development org connected to the develop branch.
     * The development org is identified via
     * - the value behind "from-org:" (must be specified manually by the developer), or
     * - the target branch of the original pull request (works automatically)
     * @param mainProject
     * @param prTitle
     * @param prDescription
     * @param author
     * @param sourceBranch
     * @param targetBranch
     * @param mergeCommit
     */
    void createBackPromotions(String mainProject, String prTitle, String prDescription, String author, String sourceBranch, String targetBranch, String mergeCommit) {
        Output.logLevel2Section("Create branches and back-promotion PRs for ${mergeCommit}")

        String configBranch = getConfigForToBranch(targetBranch)

        List<String> origDevOrgs = new ArrayList<>()
        Pattern devOrgPattern = Pattern.compile('^.*--from-org:([0-9a-zA-Z_-]+)(?:(?:\\W+.*?)|(?:\\s*))$')
        Matcher devOrgMatcher = prTitle =~ devOrgPattern
        if (true == devOrgMatcher.find()) {
            //If a development org has been specified in the pull request title, use this one.
            String developmentOrg = devOrgMatcher.group(1)
            origDevOrgs.add(developmentOrg)
            Output.logDebug("Found a development org ${developmentOrg} specified on the PR title (parameter --from-org). Use the following original orgs where the feature was developed from the pull request title: ${origDevOrgs.toString()}.")
        }
        else {
            //If there is no development org in the PR title, search one
            //based on the first pull request target branch.
            //This works only for forward or backward PRs.
            if ((-1 != prTitle.indexOf('--to:')) || (-1 != prTitle.indexOf('--back-to:'))) {
                Pattern backToPattern = Pattern.compile('^.*--orig-to:([0-9a-zA-Z_\\/-]+)(?:(?:\\W+.*?)|(?:\\s*))$')
                Matcher backToMatcher = prTitle =~ backToPattern
                if (true == backToMatcher.find()) {
                    String origBranch = backToMatcher.group(1)
                    String origConfigBranch = getConfigForToBranch(origBranch)
                    Object origDevOrgsObj = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][origConfigBranch]['sfdc']['fromorg']
                    if ( null != origDevOrgsObj ) {
                        if (origDevOrgsObj instanceof String) {
                            //Old configuration: only one branch name is allowed
                            origDevOrgs.add((String) origDevOrgsObj)
                        }
                        else {
                            origDevOrgs.addAll(origDevOrgsObj)
                        }
                        Output.logDebug("The PR is a forward or backward PR. Take the development org assigned to the branch ${origBranch} specified in the PR title (--orig-to parameter). Use the following original orgs where the feature was developed from the pull request title: ${origDevOrgs.toString()}.")
                    }
                    else {
                        Output.logWarn("Cannot back-promote changes because there is no development org configured for branch ${origBranch} taken from PR title ${prTitle} (parameter --orig-to).")
                        return
                    }
                }
                else {
                    Output.logWarn("Cannot back-promote changes because the original target branch for a forward or backward PR with title ${prTitle} was not found. The title must contain a paramerter --orig-to with a branch name as value.")
                    return
                }
            }
            else {
                //If there is no development org in the PR title,
                //and it is not a forward or backward PR,
                //the development org must be that org which belongs
                //to the target branch branch.
                Object origDevOrgsObj = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['sfdc']['fromorg']
                if ( null != origDevOrgsObj ) {
                    if (origDevOrgsObj instanceof String) {
                        origDevOrgs.add(origDevOrgsObj)
                        Output.logDebug("Found a single development org ${origDevOrgsObj} configured for config branch ${configBranch}. It is assumed that this org was used to implement the change.")
                    }
                    else {
                        //There are multiple development orgs configured for the target branch.
                        //The pull request title does not specify from which development org
                        //the changes come.
                        //But how can it be found out which of multiple development orgs was
                        //used to implement the change?
                        //Test if there is a default.
                        String defaultFromOrg = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['sfdc']['defaultfromorg']
                        if ( null != defaultFromOrg ) {
                            origDevOrgs.add(defaultFromOrg)
                            Output.logDebug("Found a default development org ${defaultFromOrg} configured for config branch ${configBranch}. It is assumed that this org was used to implement the change.")
                        }
                        else {
                            //As it is not possible to find out to which development orgs the changes
                            //need to be back-promoted, print a warning and do nothing.
                            Output.logWarn("There are multiple development orgs configured for config branch ${configBranch} (${origDevOrgsObj.toString()}). Cannot back-promote changes to multiple development orgs if neither the PR title nor the default configuratiohn specify that org where the changes have been implemented.")
                            return
                        }
                    }
                }
            }
        }

        //Get list of development orgs connected to the branch of this pull request
        //Originally, only one dev org was supported. Later on, a list of org names was allowed.
        Object devOrgsObj = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['sfdc']['fromorg']
        List<String> devOrgs = new ArrayList<>()
        if ( null != devOrgsObj ) {
            if (devOrgsObj instanceof String) {
                devOrgs.add(devOrgsObj)
            }
            else {
                devOrgs.addAll(devOrgsObj)
            }
        }
        Output.logDebug("Found the following development orgs for branch ${configBranch}: ${devOrgs.toString()}")
        boolean isFirst = true
        devOrgs.forEach(devOrg -> {
            //Iterate through all connected development orgs
            if ( origDevOrgs.isEmpty() || (! origDevOrgs.contains(devOrg))) {
                if ( isFirst ) {
                    //Logout from all orgs
                    Output.logLevel3Section('Logout from all orgs')
                    SfdxCLI.logoutFromAllOrgs(ciConfig, jobConfig, env)
                    isFirst = false
                }

                //Back-promotion should only happen if the original dev org and the dev org connected
                //to the target branch are different
                String baseDir = FileTools.joinPath([env.ABSSOURCEDIR, mainProject])

                Output.logLevel3Section("Login into org ${devOrg}")
                SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, baseDir, devOrg)

                //Create back-promotion branches
                String userName = ciConfig['orgs'][devOrg]['username']
                String baseBranchName = targetBranch
                Output.logLevel3Section("Create branches to back-promote ${mergeCommit} to ${devOrg}")

                int exitCode = SfdxCLI.prepareBackPromotionBranches(ciConfig, jobConfig, env, baseDir, devOrg, userName, baseBranchName, sourceBranch, mergeCommit)

                //Create PR for back-promotion
                //This can happen as soon as the branches have been created,
                //even if the branches were not correctly prepared. Developers can
                //fix them manually, but they need the PR.
                //Branches have been correctly prepared if the exit code is 120 or greater.
                String branch = sourceBranch.replace('feature/', '')
                String prSourceBranchName = "feature/${branch}--bp-to-${devOrg}"
                String prTargetBranchName = "bp-to-${devOrg}/${branch}--target"
                boolean branchesPrepared = ((120 >= exitCode) || (122 == exitCode))

                Output.logLevel3Section("Create PR from branch ${prSourceBranchName} to branch ${prTargetBranchName} to back-promote commit ${mergeCommit} into ${devOrg}")
                String targetPRId = CI.searchForPR(ciConfig, jobConfig, env, prSourceBranchName, prTargetBranchName)
                Object sourcePR = CI.getPR(ciConfig, jobConfig, env, env.PR_ID)

                String targetPRTitle = prTitle + " --back-promote-to:${devOrg}"

                Boolean draft = (0 != exitCode)
                if (null == targetPRId) {
                    targetPRId = CI.createPR(ciConfig, jobConfig, env, targetPRTitle, prDescription, prSourceBranchName, prTargetBranchName, author, draft, sourcePR)
                    Output.logSuccess("Created PR with title '${targetPRTitle}' (draft: ${draft}) from ${prSourceBranchName} to ${prTargetBranchName} using author ${author}. PR Id is ${targetPRId}")
                }
                else {
                    Output.logWarn("Warning: There is already a pull request for source branch ${prSourceBranchName} and target branch ${prTargetBranchName} with id ${targetPRId}. This PR will be re-used.")
                    if (draft) {
                        CI.convertPRToDraft(ciConfig, jobConfig, env, targetPRId, sourcePR)
                    }
                    Output.logSuccess("Updated PR with title '${targetPRTitle}' (draft: ${draft}) from ${prSourceBranchName} to ${prTargetBranchName} using author ${author}. PR Id is ${targetPRId}")
                }

                String repository = ciConfig['repkeys'][env.SRC_REP_KEY]['srcrep']
                String targetPRUrl = CI.getUIPRUrl(ciConfig, env, repository, targetPRId)
                String sourcePRUrl = CI.getUIPRUrl(ciConfig, env, repository, env.PR_ID)

                //Link the original pull request and the new pull request together
                Output.logLevel3Section("Link PR ${env.PR_ID} from and to ${targetPRId}")
                String sourcePRComment = "See also PR [${targetPRId}](${targetPRUrl})"
                CI.addPullRequestComment(ciConfig, jobConfig, env, env.PR_ID, sourcePRComment)
                String targetPRComment = "See also PR [${env.PR_ID}](${sourcePRUrl})"
                CI.addPullRequestComment(ciConfig, jobConfig, env, targetPRId, targetPRComment)

                //Add a comment whether the merge commit has already been cherry-picked or not
                String mergeComment = (branchesPrepared) ? "Branches ${prSourceBranchName} and ${prTargetBranchName} have been prepared including getting latest changes from ${devOrg} and cherry-picking merge commit ${mergeCommit} into source branch ${prSourceBranchName}" : "Branches ${prSourceBranchName} and ${prTargetBranchName} could not be successfully prepared. E.g. latest changes from ${devOrg} could not be added, or cherry-picking merge commit ${mergeCommit} into source branch ${prSourceBranchName} failed. Please check branches and manually resolve possible errors."
                CI.addPullRequestComment(ciConfig, jobConfig, env, targetPRId, mergeComment)

                //Add a comment about not retrieved components from development org
                //when the merge commit contains changes of metadata which are not simple
                //to completely get from the development org to make sure nothing is overwritten
                //before deploying changes to that org.
                if (121 == exitCode) {
                    String retrieveComment = "The merge commit ${mergeCommit} contains changes of metadata which are not simple to completely retrieve from the development org ${devOrg} to make sure nothing is overwritten before deploying changes to that org. E.g. for profiles, all the classes must be retrieved as well, or for translations the components to translate must be retrieved as well. Either perform the changes manually in the org and close the pull request, or retrieve manually complete components and commit them to the target branch ${prTargetBranchName} while resolving conflicts before continuing with the pull request."
                    CI.addPullRequestComment(ciConfig, jobConfig, env, targetPRId, retrieveComment)
                }

                //Add a comment about destructive changes.
                if (122 == exitCode) {
                    String retrieveComment = "The merge commit ${mergeCommit} contains destructive changes. The component to destroy might be used by the implementation of a new feature in the development org ${devOrg}."
                    CI.addPullRequestComment(ciConfig, jobConfig, env, targetPRId, retrieveComment)
                }

                //Add a comment for other errors
                if ((0 != exitCode) &&
                    (121 != exitCode) &&
                    (122 != exitCode)) {
                    String retrieveComment = "An error occured during back-promote process. Please check the related job: [${env.JOB_ID}](${env.CI_PROJECT_URL}/-/jobs/${env.JOB_ID})."
                    CI.addPullRequestComment(ciConfig, jobConfig, env, targetPRId, retrieveComment)
                }
            }
            else {
                Output.logDebug("The development org ${devOrg} was already handled.")
            }
        })
    }

    //Runs main build process
    private void runBuild() {
        Output.logLevel1Section('Prepare')
        try {
            Output.logLevel2Section('Echo environment')
            echoEnvironment()

            Output.logLevel2Section('Load CI config')
            loadCIConfig()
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
        //String demoProject = null
        String regressionTestProject = null
        String vlocityProject = null

        if ( env.ACTION == 'analyze' ) {
            Output.logLevel1Section('Analyze')

            String outputFileVl = 'validate-vl.txt'

            try {
                Output.logLevel2Section('Checkout source repository')
                checkoutSrc()

                Output.logLevel2Section('Determine projects to build')
                projects = SfdxProject.getProjects(ciConfig, jobConfig, env)
                mainProject = SfdxProject.getMainProject(projects)
                //demoProject = SfdxProject.getDemoProject(projects)
                regressionTestProject = SfdxProject.getRegressionTestProject(projects)
                vlocityProject = SfdxProject.getVlocityProject(projects)

                Output.logLevel2Section('Checkout PMD repository')
                checkoutPmdRules()

                String baseDir = FileTools.joinPath([env.ABSSOURCEDIR, mainProject])

                //Find all package directories to analyze
                Output.logLevel2Section('Determine package directories of ' + mainProject)
                Object projectDescriptor = SfdxProject.getSfdxProjectDescriptor(ciConfig, jobConfig, env, mainProject)
                Object packageDirectories = projectDescriptor.packageDirectories

                //Code Analyzer
                List<String> analyzeDirs = []
                packageDirectories.each{ packageDirectory ->
                    analyzeDirs.push(FileTools.joinPath([baseDir, packageDirectory.path]))
                }

                Output.logLevel2Section('Run static code analysis for ' + mainProject)
                runStaticCodeAnalysis(mainProject, baseDir, baseDir, analyzeDirs, 'full', null)

                //SonarQube
                //SonarQube.runStaticCodeAnalyzis4ApexSonar(ciConfig, jobConfig, env, env.SRC_REP_KEY, env.BUILD_NUMBER, env.BRANCH, null, null, null, baseDir)

                //Run LWC tests
                boolean lwcFound = false
                new File(baseDir).eachDirRecurse() { file->
                    if ( ('__tests__' == file.getName()) && (file.getAbsolutePath().replace('\\', '/').contains('/lwc/')) ) {
                        lwcFound = true
                    }
                }
                if (lwcFound) {
                    Output.logLevel2Section('Run Lightning Web Components tests')
                    String outputFileLwc = FileTools.joinPath([env.ABSTEMPDIR, 'lwctestresults.txt'])
                    try {
                        SfdxCLI.runLWCTests(ciConfig, jobConfig, env, baseDir, outputFileLwc)
                    }
                    finally {
                        if (new File(outputFileLwc).exists()) {
                            Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'lwctestresults.txt')
                        }
                    }
                }

                if ( null != vlocityProject ) {
                    //Vlocity needs org credentials to validate local data.
                    //Despite this it seems these credentials are never used...
                    Output.logLevel2Section('Logout from all orgs')
                    SfdxCLI.logoutFromAllOrgs(ciConfig, jobConfig, env)

                    Output.logLevel2Section("Login into org ${env.ORG}")
                    SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, FileTools.joinPath([env.RELSOURCEDIR, mainProject]), env.ORG)

                    Output.logLevel2Section('Run Vlocity local data validation for ' + env.ORG)
                    SfdxVlocityCLI.validateLocalData(ciConfig, jobConfig, env, FileTools.joinPath([env.ABSSOURCEDIR, vlocityProject]), env.ORG, FileTools.joinPath([env.ABSTEMPDIR, outputFileVl]))
                }

                //If the severity threshold is set, Code Analyzer already failed with violations of according severities.
                //If it has not been set, Code Analyzer will not fail, and new violations can be handled (if required).
                //In case new violations are handled, and severity threshold for new violations is set,
                //Code Analyzer failed with new violations of according severities.
                //If it has not been set, Code Analyzer will not fail.
                //If both severity thresholds have not been set, check now if there are violations
                //resp. new violations in a dedicated range of severities.
                //If that is true fail now.
                boolean handleNewViolations = false
                if ((null != ciConfig['codeanalyzer']) && (null != ciConfig['codeanalyzer']['handlenewviolations']) && (true == ciConfig['codeanalyzer']['handlenewviolations'])) {
                    handleNewViolations = true
                }
                else {
                    handleNewViolations = false
                }
                CodeAnalyzer.failForViolationsEqualsOrHigherThan(ciConfig, jobConfig, env, handleNewViolations)

                updateBuildStatus('SUCCESS', null, null)
                notifyUsers('SUCCESS', null, null)
            }
            catch (err) {
                updateBuildStatus('FAILED', err.getMessage(), err)
                notifyUsers('FAILED', err.getMessage(), err)
                error(err.getMessage())
            }
            finally {
                if (new File(FileTools.joinPath([env.ABSSOURCEDIR, mainProject, 'coverage'])).exists()) {
                    Zipper.zip(FileTools.joinPath([env.ABSTEMPDIR, 'lwctestresults.zip']))
                          .workingDir(pwd())
                          .files(*[FileTools.joinPath([env.RELSOURCEDIR, mainProject, 'coverage'])])
                }
                Output.logLevel1Section("Finished")
            }
        }

        if ( env.ACTION == 'backup' ) {
            Output.logLevel1Section('Backup')
            String outputFileVl = 'retrieved-vl.txt'
            try {
                Output.logLevel2Section('Checkout backup repository')
                checkoutBackup()

                Output.logLevel2Section('Logout from all orgs')
                SfdxCLI.logoutFromAllOrgs(ciConfig, jobConfig, env)

                Output.logLevel2Section("Login into org ${env.ORG}")
                SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, pwd(), env.ORG)

                Output.logLevel2Section('Remove current content')
                File backupDir = new File(FileTools.joinPath([CI.getBackupRepositoryPath(env), 'BackupDummyProject', 'force-app']))
                if (backupDir.exists()) {
                    backupDir.deleteDir()
                }
                Output.logLevel2Section('Retrieve SFDC components from ' + env.ORG)
                String baseDir = FileTools.joinPath([CI.getBackupRepositoryPath(env), 'BackupDummyProject'])
                String configDir = baseDir
                String filter = FileTools.joinPath([configDir, 'asfdx-retrievefilter-backup-' + env.ORG + '.json'])
                if (! new File(filter).exists()) {
                    filter = FileTools.joinPath([configDir, 'asfdx-retrievefilter-backup.json'])
                    if (! new File(filter).exists()) {
                        filter = FileTools.joinPath([configDir, 'asfdx-retrievefilter.json'])
                        if (! new File(filter).exists()) {
                            throw new RuntimeException('Could not find any retrieve filter in ' + configDir)
                        }
                    }
                }
                String outputDir = baseDir
                SfdxCLI.disableSourceTracking(ciConfig, jobConfig, env, baseDir, env.ORG)
                SfdxCLI.retrieve(ciConfig, jobConfig, env, baseDir, filter, configDir, env.ORG, outputDir)

                String job = FileTools.joinPath(['jobs', 'backup.yaml'])
                if (new File(FileTools.joinPath([baseDir, job])).exists()) {
                    File vlBackupDir = new File(FileTools.joinPath([env.ABSTEMPDIR, 'backuprep', 'BackupDummyProject', 'datapacks']))
                    if (vlBackupDir.exists()) {
                        vlBackupDir.deleteDir()
                    }
                    Output.logLevel2Section('Retrieve Vlocity data from ' + env.ORG)
                    SfdxVlocityCLI.retrieve(ciConfig, jobConfig, env, baseDir, job, env.ORG, FileTools.joinPath([env.ABSTEMPDIR, outputFileVl]))
                }

                if (null != ciConfig['orgs'][env.ORG]) {
                    if ( (null == ciConfig['orgs'][env.ORG]['exportaudittrail']) ||
                         (true == ciConfig['orgs'][env.ORG]['exportaudittrail']) ) {
                        Output.logLevel2Section('Get audit trail from ' + env.ORG)
                        SfdxCLI.exportAuditTrail(ciConfig, jobConfig, env, env.ORG, baseDir, outputDir)
                    }
                }

                if (null != ciConfig['orgs'][env.ORG]) {
                    if ( (null == ciConfig['orgs'][env.ORG]['exportloginhistory']) ||
                         (true == ciConfig['orgs'][env.ORG]['exportloginhistory']) ) {
                        Output.logLevel2Section('Get login history from ' + env.ORG)
                        SfdxCLI.exportLoginHistory(ciConfig, jobConfig, env, env.ORG, baseDir, outputDir)
                    }
                }
                Output.logLevel2Section('Add, commit and push content')
                commitAndPushBackup()

                updateBuildStatus('SUCCESS', null, null)
                notifyUsers('SUCCESS', null, null)
            }
            catch (err) {
                updateBuildStatus('FAILED', err.getMessage(), err)
                notifyUsers('FAILED', err.getMessage(), err)
                error(err.getMessage())
            }
            finally {
                Output.logLevel1Section("Finished")
            }
        }

        if ( env.ACTION == 'compareorgwithbranch' ) {
            //This works only for SFDX projects without packages and
            //without mdapi package directories!
            Output.logLevel1Section('Compare org with branch')

            try {
                Output.logLevel2Section('Checkout source repository')
                checkoutSrc()

                Output.logLevel2Section('Determine projects to build')
                projects = SfdxProject.getProjects(ciConfig, jobConfig, env)
                mainProject = SfdxProject.getMainProject(projects)
                //demoProject = SfdxProject.getDemoProject(projects)
                regressionTestProject = SfdxProject.getRegressionTestProject(projects)
                vlocityProject = SfdxProject.getVlocityProject(projects)

                Output.logLevel2Section('Logout from all orgs')
                SfdxCLI.logoutFromAllOrgs(ciConfig, jobConfig, env)

                Output.logLevel2Section("Login into org ${env.ORG}")
                SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, FileTools.joinPath([env.RELSOURCEDIR, mainProject]), env.ORG)

                Output.logLevel2Section('Compare SFDC components in org ' + env.ORG + ' with branch ' + env.BRANCH)
                String baseDir = FileTools.joinPath([env.ABSSOURCEDIR, mainProject])
                String configDir = baseDir
                String filter = FileTools.joinPath([configDir, 'asfdx-retrievefilter.json'])
                try {
                    SfdxCLI.disableSourceTracking(ciConfig, jobConfig, env, baseDir, env.ORG)
                    SfdxCLI.compareOrgWithBranch(ciConfig, jobConfig, env, baseDir, filter, configDir, env.ORG)
                }
                finally {
                    Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'compareorgbranch.txt')
                }

                Notifications.addOrgBranchComparisonResultsNotificationToJobConfig(ciConfig, jobConfig, env, 'ORBBRANCHCOMPARISONRESULTS', env.ABSTEMPDIR)

                if ( null != vlocityProject ) {
                    Output.logLevel2Section('Compare Vlocity data in org ' + env.ORG + ' with branch ' + env.BRANCH)
                    SfdxVlocityCLI.compareOrgWithBranch(ciConfig, jobConfig, env, env.ABSSOURCEDIR, vlocityProject, env.ORG)
                }

                updateBuildStatus('SUCCESS', null, null)
                notifyUsers('SUCCESS', null, null)
            }
            catch (err) {
                updateBuildStatus('FAILED', err.getMessage(), err)
                notifyUsers('FAILED', err.getMessage(), err)
                error(err.getMessage())
            }
            finally {
                Output.logLevel1Section("Finished")
            }
        }

        if ( env.ACTION == 'createanalyzebasereport' ) {
            Output.logLevel1Section('Create Static Code Analyzation Base Report')
            try {
                Output.logLevel2Section('Checkout source repository')
                checkoutSrc()

                Output.logLevel2Section('Determine projects to build')
                projects = SfdxProject.getProjects(ciConfig, jobConfig, env)
                mainProject = SfdxProject.getMainProject(projects)

                Output.logLevel2Section('Checkout PMD repository')
                checkoutPmdRules()

                String baseDir = FileTools.joinPath([env.ABSSOURCEDIR, mainProject])

                //Find all package directories to analyze
                Output.logLevel2Section('Determine package directories of ' + mainProject)
                Object projectDescriptor = SfdxProject.getSfdxProjectDescriptor(ciConfig, jobConfig, env, mainProject)
                Object packageDirectories = projectDescriptor.packageDirectories
                List<String> analyzeDirs = []
                packageDirectories.each{ packageDirectory ->
                    analyzeDirs.push(FileTools.joinPath([baseDir, packageDirectory.path]))
                }

                Output.logLevel2Section('Run static code analysis for Apex for ' + mainProject)
                runStaticCodeAnalysis(mainProject, baseDir, baseDir, analyzeDirs, 'full', false)

                updateBuildStatus('SUCCESS', null, null)
                notifyUsers('SUCCESS', null, null)
            }
            catch (err) {
                updateBuildStatus('FAILED', err.getMessage(), err)
                notifyUsers('FAILED', err.getMessage(), err)
                error(err.getMessage())
            }
            finally {
                Output.logLevel1Section("Finished")
            }
        }

        if ( env.ACTION == 'delete_branches' ) {
            Output.logLevel1Section('Delete branches')
            try {
                int relativeRestPeriod = (null != env.RELATIVERESTPERIOD) ? Integer.parseInt(env.RELATIVERESTPERIOD) : -30
                Date restPeriodDate = new Date()
                restPeriodDate = restPeriodDate.plus(relativeRestPeriod)

                int relativeGracePeriod = (null != env.RELATIVEGRACEPERIOD) ? Integer.parseInt(env.RELATIVEGRACEPERIOD) : -30
                Date gracePeriodDate = restPeriodDate
                gracePeriodDate = gracePeriodDate.plus(relativeGracePeriod)

                Output.logLevel2Section('Checkout source repository')
                checkoutSrc()

                Output.logLevel2Section('Search for branches')
                //Find all relevant branches
                //Only feature/* and bp-to-*/* branches needs to be handled.
                //But all other than these branches are long-living branches,
                //and there are only a few of these long-living branches.
                //Filtering out the long-living might result in additional
                //requests (e.g. one to find only branches that contain feature/
                //and another to find only branches that contain bp-to-),
                //all branches are returned.
                Date start = new Date()
                List<Branch> branches = CI.getBranches(ciConfig, jobConfig, env, env.SRC_REP_KEY)
                Date end = new Date()
                TimeDuration timeDuration = TimeCategory.minus(end, start)
                System.out.println("Found ${branches.size()} branches in ${timeDuration.seconds} seconds")
                //branches.each { branch ->
                //    System.out.println('  ' + branch)
                //}

                Output.logLevel2Section('Search for open pull requests')
                //Find all open PRs
                //Branches for open PRs should not be deleted
                start = new Date()
                List<PullRequest> pullRequests = CI.getOpenPRs(ciConfig, jobConfig, env, env.SRC_REP_KEY)
                end = new Date()
                timeDuration = TimeCategory.minus(end, start)
                System.out.println("Found ${pullRequests.size()} pull requests in ${timeDuration.seconds} seconds")
                //pullRequests.each { pullRequest ->
                //    System.out.println('  ' + pullRequest)
                //}

                Output.logLevel2Section('Find branches to report and delete')
                //Find the branches to report resp. to delete,
                //but handle only feature branches and those for backward merges
                List<Branch> branches2Report = new ArrayList<>()
                List<Branch> branches2Delete = new ArrayList<>()
                branches.each { branch ->
                    String branchName = branch.name
                    branchName = branchName.replace('refs/heads/', '')
                    if ( branchName.matches(/^feature\/.*$/) ||
                         branchName.matches(/^bp-to-.*?\/.*$/) ) {
                        //Find all pull requests for that branch
                        List<PullRequest> pullRequestsForBranch = pullRequests.findAll {pullRequest ->
                            pullRequest.sourceBranch == branch.name || pullRequest.targetBranch == branch.name
                        }
                        //System.out.println("  Pull requests for branch: " + pullRequestsForBranch.toString())

                        if ( 0 == pullRequestsForBranch.size() ) {
                            //There is no open pull request.
                            //Check the last commit for the branch
                            if ( branch.lastCommitDate <= gracePeriodDate ) {
                                //Branch was untouched for long time
                                //->delete it
                                branches2Delete.add(branch)
                                System.out.println("${branch.name}: No open PR, last commit ${branch.lastCommitDate} happened before the grace period ${gracePeriodDate} ended, delete branch")
                            }
                            else
                            if ( branch.lastCommitDate <= restPeriodDate ) {
                                //Branch was touched some time ago, but later than the grace period
                                //->report it
                                branches2Report.add(branch)
                                System.out.println("${branch.name}: No open PR, last commit ${branch.lastCommitDate} happened after the grace period ${gracePeriodDate} ended but before the rest period ${restPeriodDate} ended, report branch")
                            }
                            else {
                                //The last commit date is before the rest period
                                //System.out.println("${branch.name}: No open PR, last commit ${branch.lastCommitDate} happened later than the rest period ${restPeriodDate} ended, do neither report nor delete branch")
                            }
                        }
                        else {
                            //Do not delete branches if there is a open pull request
                            //System.out.println("${branch.name}: There is at least one open PR, do not delete branch")
                        }
                    }
                    else {
                        //System.out.println("${branch.name}: Ignore as it is no feature branch or branch for backward merges")
                    }
                }

                String resultMessage = "Found ${branches2Report.size()} branches that are reported as candidates for deletion, and ${branches2Delete.size()} branches that will be deleted."
                System.out.println(resultMessage)

                Output.logLevel2Section('Export results')
                File reportFolder = new File(env.ABSTEMPDIR)
                if ( !reportFolder.exists() ) {
                    reportFolder.mkdir()
                }
                CI.exportBranchesToDelete(ciConfig, jobConfig, env, env.ABSTEMPDIR, restPeriodDate, gracePeriodDate, branches2Report, branches2Delete, 'text,csv,json')
                if (new File(FileTools.joinPath([env.ABSTEMPDIR, 'branches2delete.txt'])).exists()) {
                    Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'branches2delete.txt')
                }
                if (new File(FileTools.joinPath([env.ABSTEMPDIR, 'branches2delete.csv'])).exists()) {
                    Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'branches2delete.csv')
                }
                if (new File(FileTools.joinPath([env.ABSTEMPDIR, 'branches2delete.json'])).exists()) {
                    Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, 'branches2delete.json')
                }

                if ( (0 < branches2Delete.size()) || (0 < branches2Report.size()) ) {
                    String fullResultMessage = resultMessage + " See artifacts for detailed list of branches."
                    if ( null == jobConfig['SUCCESSWARNING'] ) {
                        jobConfig['SUCCESSWARNING'] = fullResultMessage
                    }
                    else {
                        jobConfig['SUCCESSWARNING'] += '; ' + fullResultMessage
                    }
                }

                if ( 0 < branches2Delete.size() ) {
                    Output.logLevel2Section('Delete branches')
                    branches2Delete.each { branch ->
                        System.out.println("  ${branch.name} (${branch.lastCommitCreatorName}, ${branch.lastCommitDate})")
                        CI.deleteBranch(ciConfig, jobConfig, env, branch)
                    }
                }

                File reportFile = new File(FileTools.joinPath([env.ABSTEMPDIR, 'branches2delete']) + '.txt')
                if (reportFile.exists()) {
                    Output.logLevel2Section('Send mail')
                    String messageBody = reportFile.text
                    if ((null != env.SENDMAILTO) && ciConfig.containsKey('mail') && ((0 < branches2Delete.size()) || (0 < branches2Report.size()))) {
                        String sentFrom = ciConfig['mail']['defaultsentfrom']
                        String sentTos = env.SENDMAILTO
                        String mimeType = 'text/plain'
                        Mail.sendMail(ciConfig, jobConfig, env, "Branching deletion report for ${env.SRC_REP_KEY}", sentFrom, sentTos, null, null, messageBody, mimeType)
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
            finally {
                Output.logLevel1Section("Finished")
            }
        }

        if ( env.ACTION == 'finish_pr_action' ) {
            try {
                Output.logLevel1Section("Finish PR ${env.PR_ID} for ${env.ORG}")

                Output.logLevel2Section('Get finish information from PR ' + env.PR_ID +' notes')
                HashMap<String, String> finishJobInfos = CI.getFinishJobInformationFromPR(ciConfig, jobConfig, env, env.PR_ID)
                if ( null == finishJobInfos ) {
                    throw new RuntimeException('Could not find finish information in PR ' + env.PR_ID + ' notes')
                }

                System.out.println('ORG: ' + env.ORG)
                System.out.println('SRC_REP_KEY: ' + env.SRC_REP_KEY)
                System.out.println('PR_ID: ' + env.PR_ID)
                System.out.println('PR_TIMESTAMP: ' + finishJobInfos.get('PR_TIMESTAMP'))
                System.out.println('PR_TAG: ' + finishJobInfos.get('PR_TAG'))
                System.out.println('DEPLOY_JOB_ID: ' + finishJobInfos.get('DEPLOY_JOB_ID'))

                Output.logLevel2Section('Add the finish job id to the PR ' + env.PR_ID)
                String prComment = "Finish job is [${env.JOB_ID}](${jobConfig['JOB_URL']})."
                CI.addPullRequestComment(ciConfig, jobConfig, env, env.PR_ID, prComment)

                Output.logLevel2Section('Checkout source repository')
                checkoutSrc()

                Output.logLevel2Section('Determine projects to build')
                projects = SfdxProject.getProjects(ciConfig, jobConfig, env)
                mainProject = SfdxProject.getMainProject(projects)

                Output.logLevel2Section('Get details of PR ' + env.PR_ID)
                Object sourcePRResponseJson = CI.getPRWithMergeCommit(ciConfig, jobConfig, env, env.PR_ID)
                if (null != sourcePRResponseJson) {
                    Map<String, String> prInfos = CI.getPRInfos(ciConfig, jobConfig, env, sourcePRResponseJson)
                    String prTitle = prInfos.get('title')
                    String prDescription = prInfos.get('description')
                    String sourceBranch = prInfos.get('sourceBranch')
                    sourceBranch = sourceBranch.replaceAll(/--to-.*/, '')
                    String targetBranch = prInfos.get('targetBranch')
                    String mergeCommit = prInfos.get('mergeCommit')
                    String author = prInfos.get('author')

                    //Update issue
                    ServiceNow.updateIssues(ciConfig, jobConfig, env, env.DEPLOY_JOB_ID, env.PR_ID, prInfos)

                    //Apply tag
                    Output.logLevel2Section('Apply tag ' + finishJobInfos.get('PR_TAG') + ' on commit ' + mergeCommit)
                    if ( null != mergeCommit ) {
                        if ( null == CI.getTag(ciConfig, jobConfig, env, finishJobInfos.get('PR_TAG')) ) {
                            CI.applyTag(ciConfig, jobConfig, env, mergeCommit, finishJobInfos.get('PR_TAG'))
                            Output.logSuccess("Tag ${finishJobInfos.get('PR_TAG')} applied to ${mergeCommit}")
                        }
                        else {
                            Output.logWarn("Warning: A tag with name ${finishJobInfos.get('PR_TAG')} already exists, maybe even on another commit than on ${mergeCommit}")
                        }
                    }
                    else {
                        Output.logWarn("Warning: The PR ${env.PR_ID} does not contain a commit Id. This is unexpected.")
                    }

                    //Create next feature branches and PRs
                    createPullRequests(mainProject, prTitle, prDescription, author, sourceBranch, targetBranch, mergeCommit)

                    //Create back-promotions to development orgs
                    createBackPromotions(mainProject, prTitle, prDescription, author, sourceBranch, targetBranch, mergeCommit)
                }
                else {
                    throw new RuntimeException('Could not get PR details for PR ' + env.PR_ID)
                }
            }
            catch (err) {
                updateBuildStatus('FAILED', err.getMessage(), err)
                notifyUsers('FAILED', err.getMessage(), err)
                error(err.getMessage())
            }
            finally {
                Output.logLevel1Section("Finished")
            }
        }

        if ( env.ACTION == 'install' ) {
            Output.logLevel1Section('Install release')

            String outputFileVl = 'install-vl.txt'
            try {
                Output.logLevel2Section('Checkout release repository')
                checkoutRelease()

                //String configDir = FileTools.joinPath([env.ABSTEMPDIR, 'releaserep'])
                Output.logLevel2Section('Sparse-checkout metadata repository to get org-specific files from last dependency')
                String configDir = checkoutSrcSparse()
                if ( null == configDir ) {
                    configDir = FileTools.joinPath([env.ABSTEMPDIR, 'releaserep'])
                }

                Output.logLevel2Section('Logout from all orgs')
                SfdxCLI.logoutFromAllOrgs(ciConfig, jobConfig, env)

                Output.logLevel2Section("Login into org ${env.ORG}")
                SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, pwd(), env.ORG)

                boolean hasDevHub = ( null != ciConfig['orgs']['DevHub'])
                System.out.println('This project ' + (hasDevHub ? 'uses a DevHub' : 'does not use a DevHub. Dependencies to packages are not supported'))

                if ( hasDevHub ) {
                    Output.logLevel2Section('Login into DevHub')
                    SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, env.ABSSOURCEDIR, 'DevHub')
                }

                String baseDir = CI.getReleaseRepositoryPath(env)
                //Lock the target org to avoid trouble when multiple jobs try to
                //deploy, install or test in parallel
                //The same lock should happen in e.g. release installation job
                if ( true ) { //lock('deploy' + env.ORG) {

                    Object releaseDescriptor = Release.getReleaseDescriptor(ciConfig, jobConfig, env, baseDir)
                    if ( null != releaseDescriptor ) {
                        List<Object> dependencies = Release.getDependenciesForOrg(ciConfig, jobConfig, env, releaseDescriptor, env.ORG)
                        Release.addDependencySummaryToJobConfig(ciConfig, jobConfig, env, baseDir, dependencies)
                    }

                    Output.logLevel2Section('Install SFDC into org '  + env.ORG)
                    SfdxCLI.disableSourceTracking(ciConfig, jobConfig, env, baseDir, env.ORG)
                    installRelease(baseDir, configDir, env.ORG, env.CHECKONLY, env.FILTER, env.STEPSTOEXECUTE, env.DEPENDENCIESTOHANDLE, env.VALIDATEDDEPLOYREQUESTIDS, env.TESTLEVEL, env.RUNTESTS, env.DEPLOYPOLLINTERVAL)

                    def vlocityReleaseDescriptor = FileTools.joinPath([baseDir, 'release-vl.json'])
                    if (new File(vlocityReleaseDescriptor).exists()) {
                        Output.logLevel2Section('Install Vlocity data into org ' + env.ORG)
                        SfdxVlocityCLI.installRelease(ciConfig, jobConfig, env, baseDir, 'release-vl.json', env.ORG, FileTools.joinPath([env.ABSTEMPDIR, outputFileVl]))
                        //File file = new File(FileTools.joinPath([pwd(), 'InstallPackageVl.zip']))
                        //if (file.exists()) {file.delete()}
                        //Zipper.zip(FileTools.joinPath([env.ABSTEMPDIR, 'InstallPackageVl.zip']))
                        //      .workingDir(FileTools.joinPath([CI.getReleaseRepositoryPath(env), 'projects-vl']))
                        //      .files(*['.'])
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
            finally {
                Output.logLevel1Section("Finished")
            }
        }

        if ( env.ACTION == 'test' ) {
            Output.logLevel1Section('Run tests')

            String baseDir = null
            String apexTestLogFile = FileTools.joinPath([env.ABSTEMPDIR, 'apextests.txt'])
            String coverageFileBaseName = FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'coverage'])
            String singleClassCoverageViolationsReportFileBaseName = FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'coverage-violations'])
            try {
                if ( ( null != env.SRC_REP_KEY ) && ( ! env.SRC_REP_KEY.trim().isEmpty() ) ){
                    Output.logLevel2Section('Checkout source repository')
                    checkoutSrc()

                    Output.logLevel2Section('Determine projects to build')
                    projects = SfdxProject.getProjects(ciConfig, jobConfig, env)
                    mainProject = SfdxProject.getMainProject(projects)
                    //demoProject = SfdxProject.getDemoProject(projects)
                    regressionTestProject = SfdxProject.getRegressionTestProject(projects)
                }

                if ( ( null != env.ORG ) && ( ! env.ORG.trim().isEmpty() ) ) {
                    //An org is specified to use for tests
                    //What ever is in this org can be tested.
                    //But tests that need sources (regression tests, LTS tests)
                    //are hard to test as there are many unlocked packages
                    //that can contain the sources.
                    //While one SFDX project can be specified, this would
                    //execute only tests for this project.
                    Output.logLevel2Section('Logout from all orgs')
                    SfdxCLI.logoutFromAllOrgs(ciConfig, jobConfig, env)

                    Output.logLevel2Section('Login into org')
                    SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, FileTools.joinPath([env.RELSOURCEDIR, mainProject]), env.ORG)

                    //Lock the target org to avoid trouble when multiple jobs try to
                    //deploy, install or test in parallel
                    //The same lock should happen in e.g. release installation job
                    if ( true ) { //lock('deploy' + env.ORG)
                        baseDir = FileTools.joinPath([env.ABSSOURCEDIR, mainProject])

                        //Run Apex tests
                        Output.logLevel2Section('Run Apex tests in ' + env.ORG)
                        if ( ! new File(env.ABSTEMPDIR).exists()) {
                            new File(env.ABSTEMPDIR).mkdirs()
                        }
                        def getLinkClosure = { org_, name ->
                            return SfdxCLI.getUITestLink(ciConfig, jobConfig, env, org_, name)
                        }
                        String apiVersion = ciConfig['orgs'][env.ORG]['apiversion']
                        executeApexTests(baseDir, env.ORG, apiVersion, apexTestLogFile, getLinkClosure, env.ORG, coverageFileBaseName, singleClassCoverageViolationsReportFileBaseName)

                        //Run regression tests
                        //Commented out as regression tests are typically implemented differently
                        //or not at all.
                        //if ( null != regressionTestProject ) {
                        //    Output.newLevel2Section('Run regression tests for ' + regressionTestProject)
                        //    if ( ! 'prod'.equalsIgnoreCase(env.ORG)) {
                        //        Maven.runRegressionTests(ciConfig, jobConfig, env, env.ABSSOURCEDIR, env.ORG, regressionTestProject)
                        //    }
                        //    else {
                        //        System.out.println('Skip regression tests on ' + env.ORG)
                        //    }
                        //}
                    }
                }
                else {
                    //No org is specified to use for tests
                    //A scratch org will be created based on
                    //the specified source repository, and
                    //dependencies are resolved before running all tests.
                    def devHubUserName = (String)ciConfig['orgs']['DevHub']['username']
                    def scratchOrgUserName = null
                    baseDir = FileTools.joinPath([env.ABSSOURCEDIR, mainProject])
                    try {
                        Output.logLevel2Section('Logout from all orgs')
                        SfdxCLI.logoutFromAllOrgs(ciConfig, jobConfig, env)

                        Output.logLevel2Section('Login into DevHub')
                        SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, FileTools.joinPath([env.ABSSOURCEDIR, mainProject]), 'DevHub')

                        Output.logLevel2Section('Create scratch org')
                        scratchOrgUserName = SfdxCLI.createScratchOrg(ciConfig, jobConfig, env, baseDir, 'DevHub')

                        Output.logLevel2Section('Resolve dependencies for ' + scratchOrgUserName)
                        resolveDependencies(baseDir, mainProject, devHubUserName, scratchOrgUserName, true, true, true)

                        Output.logLevel2Section('Run Apex tests in ' + scratchOrgUserName)
                        if ( ! new File(env.ABSTEMPDIR).exists()) {
                            new File(env.ABSTEMPDIR).mkdirs()
                        }
                        executeApexTests(baseDir, scratchOrgUserName, null, apexTestLogFile, null, null, coverageFileBaseName, singleClassCoverageViolationsReportFileBaseName)
                    }
                    finally {
                        if ( null != scratchOrgUserName ) {
                            SfdxCLI.deleteScratchOrg(ciConfig, jobConfig, env, FileTools.joinPath([env.ABSSOURCEDIR, mainProject]), scratchOrgUserName)
                            scratchOrgUserName = null
                        }
                    }
                }

                updateBuildStatus('SUCCESS', null, null)
                notifyUsers('SUCCESS', null, null)
            }
            catch (err) {
                updateBuildStatus('FAILED', null, err)
                notifyUsers('FAILED', null, err)
                error(err.getMessage())
            }
            finally {
                if (new File(FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'regressiontests'])).exists()) {
                    Zipper.zip(FileTools.joinPath([env.ABSTEMPDIR, 'regressiontestresults.zip']))
                          .workingDir(FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'regressiontests']))
                          .exclude('**/MAVEN-target/classes/**')
                          .exclude('**/MAVEN-target/generated-sources/**')
                          .exclude('**/MAVEN-target/generated-test-sources/**')
                          .exclude('**/MAVEN-target/maven-status/**')
                          .exclude('**/MAVEN-target/test-classes/**')
                          .files(*['.'])
                }
                Output.logLevel1Section("Finished")
            }
        }
    }
}
