package com.sf.asfcitools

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
//  APEXTESTPOLLINTERVAL
//  CI_AUTO_APPROVER_CRED_TOKEN
//  CI_CRED_TOKEN
//  CI_JOB_NAME
//  CI_JOB_STARTED_AT
//  CI_PROJECT_URL
//  DEPLOYPOLLINTERVAL
//  EXTRACTNEWVIOLATIONS_LASTCOMMIT (for analyze with Code Analyzer, to create a Code Analyzer report containing only new violations, the new commit (optional, default: HEAD))
//  FINISH_PR_ACTION_TOKEN (used to trigger finish pr actions)
//  FROM_BRANCH
//  FROM_HASH
//  GIT_COMMAND
//  JOB_ID
//  MAILPASSWORD
//  MAVEN_COMMAND
//  NODE_OPTIONS
//  PROJECT_ID
//  PR_ID
//  SFDXCLIFLAGS
//  SFDX_*
//  SFDX_COMMAND
//  SERVICENOW_CLIENTID
//  SERVICENOW_CLIENTSECRET
//  SERVICENOW_PASSWORD
//  SERVICENOW_USERNAME
//  SF_*
//  SLACKACCESSTOKEN
//  SONARQUBEACCESSTOKEN
//  SONAR_COMMAND
//  SRC_REP_KEY
//  TO_BRANCH
//  VERSIONRANGE
//  VLOCITY_COMMAND
//Expects the following command line parameter:
//  workspaceDir
//  configDir
class HandlePullRequest {
    /**
     * Run main
     */
    static void main(final String[] args) throws Exception {
        Output.logTitle('HandlePullRequest')

        if ( ( null == args) || (2 > args.length ) ) {
            Output.logError('Missing 2 argument: WORKSPACE CONFIGDIR.')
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
                                     'APEXTESTPOLLINTERVAL',
                                     'CI_AUTO_APPROVER_CRED_TOKEN',
                                     'CI_CRED_TOKEN',
                                     'CI_JOB_NAME',
                                     'CI_JOB_STARTED_AT',
                                     'CI_PROJECT_URL',
                                     'DEPLOYPOLLINTERVAL',
                                     'EXTRACTNEWVIOLATIONS_LASTCOMMIT',
                                     'FINISH_PR_ACTION_TOKEN',
                                     'FROM_BRANCH',
                                     'FROM_HASH',
                                     'GIT_COMMAND',
                                     'JOB_ID',
                                     'MAVEN_COMMAND',
                                     'NODE_OPTIONS',
                                     'PROJECT_ID',
                                     'PR_ID',
                                     'SERVICENOW_CLIENTID',
                                     'SERVICENOW_CLIENTSECRET',
                                     'SERVICENOW_PASSWORD',
                                     'SERVICENOW_USERNAME',
                                     'SFDXCLIFLAGS',
                                     'SFDX_COMMAND',
                                     'SONAR_COMMAND',
                                     'SRC_REP_KEY',
                                     'TO_BRANCH',
                                     'VERSIONRANGE',
                                     'VLOCITY_COMMAND']

        def systemEnv = System.getenv()
        System.out.println('Environment is:')
        for ( String envVariable : envVariables) {
            String envValue = systemEnv.get(envVariable)
            env.put(envVariable, envValue)
            if ( (! envVariable.toLowerCase().contains('token')) &&
                 (! envVariable.toLowerCase().contains('secret')) &&
                 (! envVariable.toLowerCase().contains('pasword')) ) {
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
        //Set the default version range based on an environment variable
        //It is the variable PR_DEFAULT_VERSIONRANGE
        String versionRange = systemEnv.get('PR_DEFAULT_VERSIONRANGE')
        env.put('VERSIONRANGE', versionRange)

        HandlePullRequest hpr = new HandlePullRequest(env)
        hpr.runBuild()
    }

    private Map<String, String> env = null
    private Object ciConfig = null
    private Map<String, Object> jobConfig = null

    HandlePullRequest(Map<String, String> env) {
        this.env = env
    }

    /**
     * Ends the execution after printing a message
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
        System.out.println('APEXTESTPOLLINTERVAL: '                               + env.APEXTESTPOLLINTERVAL)
        System.out.println('DEPLOYPOLLINTERVAL: '                                 + env.DEPLOYPOLLINTERVAL)
        System.out.println('EXTRACTNEWVIOLATIONS_LASTCOMMIT: '                    + env.EXTRACTNEWVIOLATIONS_LASTCOMMIT)
        System.out.println('FROM_BRANCH: '                                        + env.FROM_BRANCH)
        System.out.println('FROM_HASH: '                                          + env.FROM_HASH)
        System.out.println('JOB_ID: '                                             + env.JOB_ID)
        System.out.println('NODE_OPTIONS: '                                       + env.NODE_OPTIONS)
        System.out.println('PROJECT_ID: '                                         + env.PROJECT_ID)
        System.out.println('PR_ID: '                                              + env.PR_ID)
        System.out.println('SERVICENOW_CLIENTID: '                                + env.SERVICENOW_CLIENTID)
        System.out.println('SERVICENOW_USERNAME: '                                + env.SERVICENOW_USERNAME)
        System.out.println('SFDXCLIFLAGS: '                                       + env.SFDXCLIFLAGS)
        System.out.println('SRC_REP_KEY: '                                        + env.SRC_REP_KEY)
        System.out.println('TO_BRANCH: '                                          + env.TO_BRANCH)
        System.out.println('VERSIONRANGE: '                                       + env.VERSIONRANGE)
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
    private Map<String, Object> defineJobConfig() {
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

        String configBranch = getConfigForToBranch(env.TO_BRANCH)

        Date jobStartTime = CI.getDateFromString(env.CI_JOB_STARTED_AT)
        jobConfig['STARTED_AT'] = jobStartTime
        String jobStartTimeStr = jobStartTime.format('yyyy-MM-dd HH:mm:ss', TimeZone.getTimeZone('UTC'))
        jobConfig['STARTED_AT_STRING'] = jobStartTimeStr

        String org = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['sfdc']['org']
        jobConfig['ORG'] = org

        String containerId = CI.getContainerId(ciConfig, jobConfig, env, env.SRC_REP_KEY)

        String repository = ciConfig['repkeys'][env.SRC_REP_KEY]['srcrep']
        jobConfig['REPOSITORY_NAME'] = repository
        jobConfig['REPOSITORY_URL'] = CI.getUIRepositoryUrl(ciConfig, repository)
        jobConfig['JOB_URL'] = CI.getUIJobUrl(ciConfig, env, repository)
        jobConfig['PR_URL'] = CI.getUIPRUrl(ciConfig, env, repository, env.PR_ID)
        jobConfig['FROM_HASH_LABEL'] = CI.getCommitLabelForRef(ciConfig, jobConfig, env, containerId, env.FROM_HASH)
        jobConfig['FROM_HASH_URL'] = CI.getCommitUrl(ciConfig, jobConfig, env, env.FROM_HASH)
        jobConfig['FROM_BRANCH_URL'] = CI.getUIRepositoryBranchUrl(ciConfig, repository, env.FROM_BRANCH)
        jobConfig['TO_BRANCH_URL'] = CI.getUIRepositoryBranchUrl(ciConfig, repository, env.TO_BRANCH)

        //Lookup for refs via git command line in the cloned repository
        jobConfig['VERSIONRANGELABEL'] = CI.addCommitsToVersionRange(ciConfig, jobConfig, env, env.ABSSOURCEDIR, null, env.VERSIONRANGE)

        return jobConfig
    }

    /**
     * Echos job config
     */
    private void echoJobConfig() {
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


        System.out.println('REPOSITORY_NAME: '+ jobConfig['REPOSITORY_NAME'])
        System.out.println('JOB_URL: ' + jobConfig['JOB_URL'])
        System.out.println('PR_URL: ' + jobConfig['PR_URL'])
        System.out.println('FROM_HASH_URL: ' + jobConfig['FROM_HASH_URL'])
        System.out.println('FROM_BRANCH_URL: ' + jobConfig['FROM_BRANCH_URL'])
        System.out.println('TO_BRANCH_URL: ' + jobConfig['TO_BRANCH_URL'])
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
        if ( null != branch ) {
            if (branch.startsWith('bp-to-')) {
                Matcher matcher = branch =~ /^(bp-to-.*?)\/.*?$/
                if (true == matcher.find()) {
                    configBranch = matcher.group(1)
                }
            }
            else
            if (branch.startsWith('release/')) {
                configBranch = 'release'
            }
            else
            if (branch.startsWith('hotfix/')) {
                configBranch = 'hotfix'
            }
        }
        return configBranch
    }

    /**
     * Updates the build status
     * @param state the new job state for the pull request (INPROGRESS, FAILED, SUCCESS)
     * @param message optional message to attach to the current build
     * @param error optional error object
     */
    private void updateBuildStatus(String state, String message, Object error) {
        Date currentTime = new Date()
        jobConfig['CURRENT_TIME'] = currentTime
        String currentTimeStr = currentTime.format('yyyy-MM-dd HH:mm:ss', TimeZone.getTimeZone('UTC'))
        jobConfig['CURRENT_TIME_STRING'] = currentTimeStr

        String configBranch = getConfigForToBranch(env.TO_BRANCH)
        CI.updatePRBuildStatus(ciConfig, jobConfig, env, configBranch, state, message, error)
    }

    /**
     * Notify users about job result
     * @param state
     * @param message optional message to attach to the current build
     * @param error
     */
    @SuppressWarnings('unused')
    private void notifyUsers(String state, String message, Object error) {
        String configBranch = getConfigForToBranch(env.TO_BRANCH)
        String repKey = env.SRC_REP_KEY
        if ( ciConfig.containsKey('mail') ) {
            Mail.notifyPRUsers(ciConfig, jobConfig, env, repKey, configBranch, state, message, error)
        }
        if ( ciConfig.containsKey('slack') ) {
            Slack.notifyPRUsers(ciConfig, jobConfig, env, repKey, configBranch, state, message, error)
        }
        if ( ciConfig.containsKey('teams') ) {
            Teams.notifyPRUsers(ciConfig, jobConfig, env, repKey, configBranch, state, message, error)
        }
        if ( ciConfig.containsKey('chatter') ) {
            Chatter.notifyPRUsers(ciConfig, jobConfig, env, repKey, configBranch, state, message, error)
        }

        if ( ciConfig.containsKey('alm') ) {
            CI.handlePREvent(ciConfig, jobConfig, env, repKey, configBranch, env.ACTION, state, message, error)
        }
        if ( ciConfig.containsKey('servicenow') ) {
            ServiceNow.handlePREvent(ciConfig, jobConfig, env, repKey, configBranch, env.ACTION, state, message, error)
        }
    }

    /**
     * Check if this pull request is allowed at all
     * It is allowed if there is a from branch listed in ci config json configuration for the target branch in key allowspullrequestfrombranches.
     * In case the from branch starts with the prefix configured for the to branch in key allowspullrequestfrombrancheswithprefix,
     * it is assumed that this is a feature branch, and pull requests from the feature branch
     * are also allowed
     * @return true for allowed
     */
    private boolean checkPullRequestAllowed() {
        String configBranch = getConfigForToBranch(env.TO_BRANCH)
        def allowedBranches = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['git']['allowspullrequestfrombranches']
        boolean pullRequestAllowed = false
        System.out.println('Checking branches in ' + allowedBranches)
        allowedBranches.each { branch ->
            if ( branch == env.FROM_BRANCH ) {
                pullRequestAllowed = true
            }
        }
        if ( ! pullRequestAllowed ) {
            Object featureBranchPrefixObj = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['git']['allowspullrequestfrombrancheswithprefix']
            List<String> featureBranchPrefixes = []
            if ( null != featureBranchPrefixObj ) {
                if (featureBranchPrefixObj instanceof String) {
                    //Old configuration: only one branch name is allowed
                    featureBranchPrefixes.push((String) featureBranchPrefixObj)
                }
                else {
                    //New configuration: a list of branch names is allowed
                    featureBranchPrefixes.addAll(featureBranchPrefixObj)
                }
            }
            System.out.println('Checking for feature branch prefixes ' + featureBranchPrefixes.join(','))
            for ( String featureBranchPrefix : featureBranchPrefixes ) {
                System.out.println('Checking that from branch ' + env.FROM_BRANCH + ' is a feature branch supported by ' + env.TO_BRANCH + ' matching to ' + featureBranchPrefix)
                if (env.FROM_BRANCH.startsWith(featureBranchPrefix)) {
                    pullRequestAllowed = true
                    break
                }
            }
        }
        if ( ! pullRequestAllowed ) {
            Output.logWarn('Branch ' + env.FROM_BRANCH + ' is not a supported feature branch for ' + env.TO_BRANCH)
        }
        return pullRequestAllowed
    }

    /**
     * Check if this pull request source branch references required issues
     * For some branches, it might be required that a branch name references an issue to proceed with the PR.
     * @parm configBranch
     * @parm branch
     * @parm approvalRequired
     * @return true for all required issues exist.
     */
    private boolean checkRequiredIssues(String configBranch, String branch, boolean approvalRequired) {
        String key = (approvalRequired) ? 'approval-required' : 'approval-not-required'
        if ( (null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['requiredissues']) &&
             (null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['requiredissues'][key])) {
            def pattern = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['requiredissues'][key]
            if ( null != pattern ) {
                Pattern finalPattern = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE)
                Matcher matcher = finalPattern.matcher(env.FROM_BRANCH)
                return matcher.find()
            }
        }
        return true
    }

    /**
     * Checks out the source repository and merges the pull request
     * Does also a commit, but no push
     */
    private void checkoutSrcAndMerge() {
        String baseDirName = env.ABSSOURCEDIR
        CI.checkoutSrcAndMerge(ciConfig, jobConfig, env, baseDirName)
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
        System.out.println('Create source pmd folder ' + baseDirName)
        baseDir.mkdirs()

        String repBranch = (null != ciConfig['pmd']['branch']) ? ciConfig['pmd']['branch'] : 'master'
        Git.checkout(ciConfig, jobConfig, env, baseDirName, (String)ciConfig['pmd']['repository'], repBranch)
    }

    /**
     * Pushes changes of the source repository to the remote server
     * Commit is done during checkout-merge
     */
    def commitAndPush() {
        String baseDirName = env.ABSSOURCEDIR
        String repository = (String)ciConfig['repkeys'][env.SRC_REP_KEY]['srcrep']
        String commitId = Git.push(ciConfig, jobConfig, env, baseDirName, repository, env.TO_BRANCH, 'Automatic commit after PR ' + env.PR_ID + ' is deployed')
        if ( null != commitId ) {
            String containerId = CI.getContainerId(ciConfig, jobConfig, env, env.SRC_REP_KEY)
            System.out.println("Commit Id: ${commitId} in repository ${repository}")
            Notifications.addCommitLinkNotificationToJobConfig(ciConfig, jobConfig, env, containerId, 'COMMIT', commitId)
        }
    }

    /**
     * Pushes changes of the source repository to the remote server
     * Commit is done during checkout-merge
     * @param tag
     */
    def tag(String tag) {
        String baseDirName = env.ABSSOURCEDIR
        Git.tag(ciConfig, jobConfig, env, baseDirName, (String)ciConfig['repkeys'][env.SRC_REP_KEY]['srcrep'], tag)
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
        CodeAnalyzer.updateClassPathAndRuleSetsInConfigFile(ciConfig, jobConfig, env, baseDir, pmdCustomDir, toFilePath, toFilePath)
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

                //There are no violations that have a higher severity than the configured severity threshold,
                //or the severity threshold has not been specified.
                //Check if there are violations, and return a warning if so.
                String reportFilePath = FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer.json'])
                String exportReportBaseFilePath = FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer'])
                CodeAnalyzerExportReport exportReport = new CodeAnalyzerExportReport(mainProject, reportFilePath, exportReportBaseFilePath, 'codeclimate')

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
            //Copy the xml report from base, and store it into the temp directory.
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
     * Sets package directory pathes and other information into each package directory
     * @param mainProject
     * @param packageDirectories
     * @param org
     */
    def setPackageDirectoryPathes(String mainProject, Object packageDirectories, String org) {
        packageDirectories.each{ packageDirectory ->
            if (packageDirectory.isUnpacked) {
                //SFDX project without package version
                //Use the previously created deployment package
                //and the temp folder as source dir
                packageDirectory.relBaseDir = FileTools.joinPath([env.RELSOURCEDIR, 'temp', 'delta-package', org, mainProject])
                packageDirectory.absBaseDir = FileTools.joinPath([pwd(), packageDirectory.relBaseDir])
                packageDirectory.relAnalyzeDir = FileTools.joinPath([packageDirectory.relBaseDir, packageDirectory.path])
                packageDirectory.absAnalyzeDir = FileTools.joinPath([pwd(), packageDirectory.relAnalyzeDir])
                packageDirectory.sourceDir = packageDirectory.absAnalyzeDir

                if (packageDirectory.isMdapiPackage) {
                    packageDirectory.containsChanges = new File(packageDirectory.absAnalyzeDir).exists()
                }
            }
            else
            if (!packageDirectory.isOrgDependent) {
                //The package is not org-dependent
                //Simply take the normal source dir
                packageDirectory.relBaseDir = FileTools.joinPath([env.RELSOURCEDIR, mainProject])
                packageDirectory.absBaseDir = FileTools.joinPath([pwd(), packageDirectory.relBaseDir])
                packageDirectory.relAnalyzeDir = FileTools.joinPath([env.RELSOURCEDIR, 'temp', 'delta-package', org, mainProject, packageDirectory.path])
                packageDirectory.absAnalyzeDir = FileTools.joinPath([pwd(), packageDirectory.relAnalyzeDir])
                packageDirectory.sourceDir = FileTools.joinPath([packageDirectory.absBaseDir, packageDirectory.path])
            }
            else {
                //The package is org-dependent
                //Use the previously created deployment package
                //and the temp folder as source dir
                packageDirectory.relBaseDir = FileTools.joinPath([env.RELSOURCEDIR, mainProject])
                packageDirectory.absBaseDir = FileTools.joinPath([pwd(), packageDirectory.relBaseDir])
                packageDirectory.relAnalyzeDir = FileTools.joinPath([env.RELSOURCEDIR, 'temp', 'delta-package', org, mainProject, packageDirectory.path])
                packageDirectory.absAnalyzeDir = FileTools.joinPath([pwd(), packageDirectory.relAnalyzeDir])
                packageDirectory.sourceDir = FileTools.joinPath([packageDirectory.absBaseDir, packageDirectory.path])
            }
        }
    }

    /**
     * Validates all package directories
     * @param mainProject
     * @param packageDirectories
     * @param org used for unpacked package directories and for org-dependent package versions
     * @param scratchOrgUserName used for package directories with a org-independent package version
     * @param devHubUserName
     * @param tests
     * @param outputFileDeploy
     * @param outputFileDeployExt
     * @param outputFileApex
     * @param outputFileApexExt
     * @return the scratchOrgUserName if a new scratch org has been created for validation purposes
     */
    def validatePackages(String mainProject, Object packageDirectories, String org, String scratchOrgUserName, String devHubUserName, String tests, String outputFileDeploy, String outputFileDeployExt, String outputFileApex, String outputFileApexExt) {
        List<String> resultingValidatedDeployRequestIds = new ArrayList<>()
        List<String> resultingTestRunIds = new ArrayList<>()
        packageDirectories.each{ packageDirectory ->
            if ( packageDirectory.isUnpacked ) {
                //SFDX project without package version
                //Unpacked package directories cannot depend
                //on other packages.
                //Run a validation deployment, during which mdapi
                //package directories are also handled
                //This also executes Apex tests
                //Ignore mdapi packages as they are implicitely handled
                if ( !packageDirectory.isMdapiPackage ) {
                    if (packageDirectory.containsChanges) {
                        Output.logLevel3Section('Validate SFDC delta deployment package ' + packageDirectory.path + ' in ' + org)

                        List<String> valDeplIds
                        try {
                            valDeplIds = SfdxCLI.deployDeltaDeploymentPackage(ciConfig, jobConfig, env, env.ABSSOURCEDIR, org, mainProject, packageDirectory.path, true, null, tests, env.DEPLOYPOLLINTERVAL, FileTools.joinPath([env.ABSTEMPDIR, outputFileDeploy + packageDirectory.path + outputFileDeployExt]))
                            if ( null != valDeplIds ) {
                                resultingValidatedDeployRequestIds.addAll(valDeplIds)
                            }
                        }
                        finally {
                            Notifications.addArtifactsNotificationToJobConfig(ciConfig, jobConfig, env, env.ABSTEMPDIR, env.ABSTEMPDIR, 'apextestresults-*.txt')
                            Notifications.addArtifactsNotificationToJobConfig(ciConfig, jobConfig, env, env.ABSTEMPDIR, env.ABSTEMPDIR, 'coverage-*.txt')

                            Notifications.addTestResultsNotificationToJobConfig(ciConfig, jobConfig, env, 'TESTRESULTS', env.ABSTEMPDIR, 'apextestresults-*.json')
                        }
                    }
                    else {
                        System.out.println('Skip validation of SFDC delta deployment package ' + packageDirectory.path + ' as there is nothing to validate in ' + packageDirectory.absAnalyzeDir)
                    }
                }
                else {
                    System.out.println('Skip package directoy ' + packageDirectory.path + ' as it will be implicitely handled as part of the other package directories.')
                }
            }
            else
            if ( ! packageDirectory.isOrgDependent ) {
                //SFDX project with package version that is not org-dependent
                //Dependencies are resolved before validation. mdapi
                //components should also reside in the package directory
                //to avoid trouble during building a package version.
                //Create a scratch org, validate package creation by
                //  resolving only packages, deploying package directory components
                //  and running Apex tests
                //followed by full tests via
                //  resolving dependencies including mdapi package directories,
                //  and run Apex tests.
                if (packageDirectory.containsChanges) {
                    Output.logLevel2Section('Create Scratch org for ' + packageDirectory.path)
                    if ( null == scratchOrgUserName ) {
                        scratchOrgUserName = SfdxCLI.createScratchOrg(ciConfig, jobConfig, env, packageDirectory.absBaseDir, 'DevHub')
                        System.out.println('Scratch org user name is ' + scratchOrgUserName)
                    }
                    else {
                        //This might create trouble if there are two packages
                        //which are not related to each other.
                        //In that case, the reused scratch org would contain
                        //components from the first package, which might be
                        //confusing. But normally it is expected that one
                        //package of an SFDX project adds features to the
                        //previous package of the same SFDX project, and in
                        //that case it should be fine.
                        System.out.println('Reuse existing scratch org with user name ' + scratchOrgUserName)
                    }

                    Output.logLevel3Section('Validate package creation of ' + packageDirectory.path + ' in ' + scratchOrgUserName)
                    SfdxCLI.resolveDependencies(ciConfig, jobConfig, env, packageDirectory.absBaseDir, packageDirectory.path, null, devHubUserName, scratchOrgUserName, false, false, false, env.DEPLOYPOLLINTERVAL)
                    Output.logSuccess('Validation deployment succeeds so package ' + packageDirectory.path + ' creation will also be successful')

                    Output.logLevel3Section('Prepare Apex test execution for ' + packageDirectory.path + ' for ' + scratchOrgUserName)
                    SfdxCLI.resolveDependencies(ciConfig, jobConfig, env, packageDirectory.absBaseDir, packageDirectory.path, null, devHubUserName, scratchOrgUserName, true, true, true, env.DEPLOYPOLLINTERVAL)

                    Output.logLevel3Section('Run separate Apex tests in ' + scratchOrgUserName)
                    String apiVersion = null
                    String testLevel = (null == tests) ? null : 'RunSpecifiedTests'
                    List<String> testRunIds
                    try {
                        testRunIds = SfdxCLI.runApexTests(ciConfig, jobConfig, env, FileTools.joinPath([env.ABSSOURCEDIR, mainProject]), scratchOrgUserName, apiVersion, testLevel, tests, 'true', null, env.APEXTESTPOLLINTERVAL, env.APEXDEBUGLOGPOLLINTERVAL, FileTools.joinPath([env.ABSTEMPDIR, outputFileApex + packageDirectory.path + outputFileApexExt]))
                        if ( null != testRunIds ) {
                            resultingTestRunIds.addAll(testRunIds)
                        }
                    }
                    finally {
                        Notifications.addArtifactsNotificationToJobConfig(ciConfig, jobConfig, env, env.ABSTEMPDIR, env.ABSTEMPDIR, 'apextestresults-*.txt')
                        Notifications.addArtifactsNotificationToJobConfig(ciConfig, jobConfig, env, env.ABSTEMPDIR, env.ABSTEMPDIR, 'coverage-*.txt')

                        Notifications.addTestResultsNotificationToJobConfig(ciConfig, jobConfig, env, 'TESTRESULTS', env.ABSTEMPDIR, 'apextestresults-*.json')
                    }
                }
                else {
                    System.out.println('Skip validation of package ' + packageDirectory.path + ' as there is nothing to validate in ' + packageDirectory.sourceDir)
                }
            }
            else {
                //SFDX project with package version that is org-dependent
                //The package itself cannot be dependent from other packages,
                //and all referenced metadata components must already exist in
                //the target org before validation.
                //Run a validation deployment similar to projects without
                //packages during which mdapi package directories are also handled.
                //There is no validation during package creation so unpacked components
                //might be referenced. The references are validated only when the package is installed.
                //Apex tests are executed during validation deployment.
                if (packageDirectory.containsChanges) {
                    Output.logLevel2Section('Validate org-dependent package creation of ' + packageDirectory.path + ' in ' + org)
                    List<String> valDeplIds
                    try {
                        valDeplIds = SfdxCLI.deployDeltaDeploymentPackage(ciConfig, jobConfig, env, env.ABSSOURCEDIR, org, mainProject, packageDirectory.path, true, null, tests, env.DEPLOYPOLLINTERVAL, FileTools.joinPath([env.ABSTEMPDIR, outputFileDeploy + packageDirectory.path + outputFileDeployExt]))
                        if ( null != valDeplIds ) {
                            resultingValidatedDeployRequestIds.addAll(valDeplIds)
                        }
                    }
                    finally {
                        Notifications.addArtifactsNotificationToJobConfig(ciConfig, jobConfig, env, env.ABSTEMPDIR, env.ABSTEMPDIR, 'apextestresults-*.txt')
                        Notifications.addArtifactsNotificationToJobConfig(ciConfig, jobConfig, env, env.ABSTEMPDIR, env.ABSTEMPDIR, 'coverage-*.txt')

                        Notifications.addTestResultsNotificationToJobConfig(ciConfig, jobConfig, env, 'TESTRESULTS', env.ABSTEMPDIR, 'apextestresults-*.json')
                    }

                    Output.logSuccess('Validation deployment succeeds so creation of package ' + packageDirectory.path + ' will also be successful')
                }
                else {
                    System.out.println('Skip validation of org-dependent package creation as there is nothing to validate in ' + packageDirectory.sourceDir)
                }
            }
        }

        if ( 0 < resultingValidatedDeployRequestIds.size() ) {
            //Assign validated deploy request Ids to pull request so they can later be used by quick deploy
            System.out.println('Assign ' + resultingValidatedDeployRequestIds.size() + ' validated deploy request Ids to PR ' + env.PR_ID + ': ' + resultingValidatedDeployRequestIds.join(','))
            CI.assignValidatedDeployRequestIdsToPR(ciConfig, jobConfig, env, env.PR_ID, resultingValidatedDeployRequestIds)
        }
        def getLinkClosure1 = { org_, name ->
            return SfdxCLI.getUIDeployLink(ciConfig, jobConfig, env, org_, name)
        }
        Notifications.addOrgLinksNotificationToJobConfig(ciConfig, jobConfig, env, 'VALIDATEDDEPLOYMENTS', resultingValidatedDeployRequestIds, getLinkClosure1, ((null == scratchOrgUserName) ? org : null))

        def getLinkClosure2 = { org_, name ->
            return SfdxCLI.getUITestLink(ciConfig, jobConfig, env, org_, name)
        }
        Notifications.addOrgLinksNotificationToJobConfig(ciConfig, jobConfig, env, 'TESTRUNS', resultingTestRunIds, getLinkClosure2, ((null == scratchOrgUserName) ? org : null))

        return scratchOrgUserName
    }

    /**
     * Run Apex tests if required after creating or installing a package version.
     * @param mainProject
     * @param packageDirectories
     * @param org
     * @param outputFileApex
     */
    def runApexTests(String mainProject, Object packageDirectories, String org, String outputFileApex) {
        Output.logLevel2Section('Detect whether separate Apex tests are required')
        boolean apexRelatedPatternFound = false
        List<String> testRunIds = null
        packageDirectories.each{ packageDirectory ->
            //No tests are executed for unpacked package directories.
            if ( ! packageDirectory.isUnpacked ) {
                if (packageDirectory.containsChanges) {
                    apexRelatedPatternFound = SfdxCLI.containsApexRelatedComponents(packageDirectory.relAnalyzeDir)
                }
            }
        }
        if ( true == apexRelatedPatternFound) {
            System.out.println('Apex-related components have been found so separate Apex tests are required')

            Output.logLevel2Section('Run separate Apex tests in ' + org)
            String apiVersion = ciConfig['orgs'][org]['apiversion']
            testRunIds = SfdxCLI.runApexTests(ciConfig, jobConfig, env, FileTools.joinPath([env.ABSSOURCEDIR, mainProject]), org, apiVersion, null, null, 'true', null, env.APEXTESTPOLLINTERVAL, env.APEXDEBUGLOGPOLLINTERVAL, FileTools.joinPath([env.ABSTEMPDIR, outputFileApex]))
        }
        else {
            System.out.println('Separate Apex tests are not required')
        }

        def getLinkClosure = { org_, name ->
            return SfdxCLI.getUITestLink(ciConfig, jobConfig, env, org_, name)
        }
        Notifications.addOrgLinksNotificationToJobConfig(ciConfig, jobConfig, env, 'TESTRUN', testRunIds, getLinkClosure, org)

        Notifications.addArtifactsNotificationToJobConfig(ciConfig, jobConfig, env, env.ABSTEMPDIR, env.ABSTEMPDIR, 'apextestresults-*.txt')
        Notifications.addArtifactsNotificationToJobConfig(ciConfig, jobConfig, env, env.ABSTEMPDIR, env.ABSTEMPDIR, 'coverage-*.txt')

        Notifications.addTestResultsNotificationToJobConfig(ciConfig, jobConfig, env, 'TESTRESULTS', env.ABSTEMPDIR, 'apextestresults-*.json')
    }

    /**
     * Create package versions for each package directory
     * @param mainProject
     * @param packageDirectories
     * @param devHubUserName
     * @param existingPackages
     * @param timeStamp
     * @return tag name related to the default package directory if that is packed, else null
     */
    def createPackageVersion(String mainProject, Object packageDirectories, String devHubUserName, Object existingPackages, String timeStamp) {
        String mainPackageTag = null
        packageDirectories.each { packageDirectory ->
            if (!packageDirectory.isUnpacked) {
                //SFDX project with package version
                //The package is or is not org-dependent - it doesn't matter here.
                if (packageDirectory.containsChanges) {
                    Output.logLevel2Section('Build package version for ' + packageDirectory.path)

                    Object existingPackage = existingPackages.get(packageDirectory.package)
                    String installationKeyCredId = ciConfig['repkeys'][env.SRC_REP_KEY]['installationkeycredid']

                    SfdxCLI.createPackageVersion(ciConfig, jobConfig, env, packageDirectory, devHubUserName, installationKeyCredId)
                    //Get package version build number
                    Object latestPackageVersionBuild = SfdxCLI.getLatestPackageVersionBuild(ciConfig, jobConfig, env, packageDirectory.absBaseDir, devHubUserName, existingPackage)
                    packageDirectory.latestPackageVersionBuild = latestPackageVersionBuild

                    Output.logLevel2Section('Update tag and version name in package version for ' + packageDirectory.path)
                    String packageTag = latestPackageVersionBuild['Package2Name'].toUpperCase() + '_' + latestPackageVersionBuild['Version'] + '_' + timeStamp + '_BUILD'
                    SfdxCLI.updatePackageVersionBuild(ciConfig, jobConfig, env, packageDirectory, devHubUserName, installationKeyCredId, packageTag)
                }

                //The tag in Git uses the main package name
                if ( packageDirectory.default ) {
                    Object existingPackage = existingPackages.get(packageDirectory.package)
                    Object latestPackageVersionBuild = SfdxCLI.getLatestPackageVersionBuild(ciConfig, jobConfig, env, packageDirectory.absBaseDir, devHubUserName, existingPackage)
                    mainPackageTag = latestPackageVersionBuild['Package2Name'].toUpperCase() + '_' + latestPackageVersionBuild['Version'] + '_' + timeStamp + '_BUILD'
                }
            }
        }
        return mainPackageTag
    }

    /**
     * Deploy all package directories
     * @param mainProject
     * @param packageDirectories
     * @param org
     * @param tests
     * @param outputFileDeploy
     * @param outputFileDeployExt
     */
    def deployPackages(String mainProject, Object packageDirectories, String org, String tests, String outputFileDeploy, String outputFileDeployExt) {
        boolean useQuickDeploy = true
        if ( (null != ciConfig['orgs'][org]['quickdeploy']) && (false == ciConfig['orgs'][org]['quickdeploy']) ) {
            useQuickDeploy = false
        }

        List<String> validatedDeployRequestIds = null
        if ( useQuickDeploy ) {
            Output.logLevel3Section('Lookup for validated deploy request Id on PR ' + env.PR_ID)
            validatedDeployRequestIds = CI.getValidatedDeployRequestIdsFromPR(ciConfig, jobConfig, env, env.PR_ID)
            if ( null != validatedDeployRequestIds ) {
                System.out.println('Found ' + validatedDeployRequestIds.size() + ' validated deploy request Ids from PR ' + env.PR_ID + ': ' + validatedDeployRequestIds.join(','))
                jobConfig['VALIDATEDDEPLOYREQUESTIDS'] = validatedDeployRequestIds.join(', ')
            }
            else {
                System.out.println('Did not find validated deploy request Ids. Continue with normal deployments')
            }
        }

        List<String> resultingDeployRequestIds = null
        packageDirectories.each{ packageDirectory ->
            if (packageDirectory.isUnpacked) {
                //SFDX project without package version
                //Unpacked package directories cannot depend
                //on other packages.
                //Deploy the package, during which mdapi
                //package directories are also handled
                //This also executes Apex tests
                //Ignore mdapi packages as they are implicitely handled
                if (!packageDirectory.isMdapiPackage) {
                    if (packageDirectory.containsChanges) {
                        Output.logLevel3Section('Deploy SFDC delta deployment package ' + packageDirectory.path + ' to ' + org)
                        resultingDeployRequestIds = SfdxCLI.deployDeltaDeploymentPackage(ciConfig, jobConfig, env, env.ABSSOURCEDIR, org, mainProject, packageDirectory.path, false, validatedDeployRequestIds, tests, env.DEPLOYPOLLINTERVAL, FileTools.joinPath([env.ABSTEMPDIR, outputFileDeploy + packageDirectory.path + outputFileDeployExt]))
                    }
                    else {
                        System.out.println('Skip deployment of SFDC delta package as there is nothing to deploy in ' + packageDirectory.sourceDir)
                    }
                }
                else {
                    System.out.println('Skip package directoy ' + packageDirectory.path + ' as it will be implicitely handled as part of the other package directories.')
                }
            }
        }

        def getLinkClosure = { org_, name ->
            return SfdxCLI.getUIDeployLink(ciConfig, jobConfig, env, org_, name)
        }
        Notifications.addOrgLinksNotificationToJobConfig(ciConfig, jobConfig, env, 'DEPLOYMENTS', resultingDeployRequestIds, getLinkClosure, org)

        Notifications.addArtifactsNotificationToJobConfig(ciConfig, jobConfig, env, env.ABSTEMPDIR, env.ABSTEMPDIR, 'apextestresults-*.txt')
        Notifications.addArtifactsNotificationToJobConfig(ciConfig, jobConfig, env, env.ABSTEMPDIR, env.ABSTEMPDIR, 'coverage-*.txt')

        Notifications.addTestResultsNotificationToJobConfig(ciConfig, jobConfig, env, 'TESTRESULTS', env.ABSTEMPDIR, 'apextestresults-*.json')
    }

    /**
     * Installs all package directories
     * @param mainProject
     * @param packageDirectories
     * @param org
     */
    def installPackages(String mainProject, Object packageDirectories, String org) {
        packageDirectories.each{ packageDirectory ->
            if ( !packageDirectory.isUnpacked ) {
                //SFDX project with a package version
                //If the package is not org-dependent, all dependencies
                //should already be installed in the org.
                //If the package is org-dependent, dependencies are not
                //allowed, and all referenced components must exist
                //either in mdapi package directories or found its way
                //to the org in another way.
                //Install package version - mdapi packages are handled during this.
                if ( packageDirectory.containsChanges ) {
                    Output.logLevel2Section('Install package version ' + packageDirectory.latestPackageVersionBuild.Package2Name.toUpperCase() + ' / ' + packageDirectory.latestPackageVersionBuild.Version)
                    SfdxCLI.installPackage(ciConfig, jobConfig, env, packageDirectory.absBaseDir, packageDirectory.absBaseDir, packageDirectory.path, org, env.DEPLOYPOLLINTERVAL)
                }
            }
        }
    }

   /**
    * Runs main build process
    */
    void runBuild() {
        Output.logLevel1Section('Prepare')
        try {
            Output.logLevel2Section('Echo Environment')
            echoEnvironment()

            Output.logLevel2Section('Load CI config')
            loadCIConfig()
            CI.echoCIConfig(ciConfig)

            Output.logLevel2Section('Define job config')
            jobConfig = defineJobConfig()
            echoJobConfig()
        }
        catch(Exception err) {
            error(err.getMessage())
        }

        Object projects = null
        String mainProject = null
        //String demoProject = null
        String regressionTestProject = null
        String vlocityProject = null
        String timeStamp = new Date().format('yyyyMMdd-HHmmss', TimeZone.getTimeZone('UTC'))
        boolean hasDevHub = false
        String configBranch = null
        String org = null
        String scratchOrgUserName = null
        String mainPackageTag = null
        Object packageDirectories
        Object existingPackages = null
        boolean projectHasAnyUnpackagedDirectory = false
        boolean projectHasAnyPackagedDirectory = false
        boolean projectHasAnyOrgDependentPackagedDirectory = false
        Object mdapiPrePackage = null
        Object mdapiPostPackage = null
        String vlocitySourceDir = null

        try {
            String devHubUserName = ( null != ciConfig['orgs']['DevHub']) ? ciConfig['orgs']['DevHub']['username'] : null

            try {
                updateBuildStatus('INPROGRESS', null, null)

                Output.logLevel2Section('Check whether pull request is allowed')
                def pullRequestAllowed = checkPullRequestAllowed()
                if ( ! pullRequestAllowed) {
                    updateBuildStatus('FAILED', 'Could not handle pull request ' + env.PR_ID + ' from ' + env.FROM_BRANCH + ' to ' + env.TO_BRANCH + ' as it is not allowed', null)
                    notifyUsers('FAILED', 'Could not handle pull request ' + env.PR_ID + ' from ' + env.FROM_BRANCH + ' to ' + env.TO_BRANCH + ' as it is not allowed', null)
                    error('Could not handle pull request ' + env.PR_ID + ' from ' + env.FROM_BRANCH + ' to ' + env.TO_BRANCH + ' as it is not allowed')
                }

                Output.logLevel2Section('Checkout source repository')
                checkoutSrcAndMerge()

                Output.logLevel2Section('Determine projects to build')
                projects = SfdxProject.getProjects(ciConfig, jobConfig, env)
                mainProject = SfdxProject.getMainProject(projects)
                //demoProject = SfdxProject.getDemoProject(projects)
                regressionTestProject = SfdxProject.getRegressionTestProject(projects)
                vlocityProject = SfdxProject.getVlocityProject(projects)

                Output.logLevel2Section('Analyze main project to build ' + mainProject)
                Object projectDescriptor = SfdxProject.getSfdxProjectDescriptor(ciConfig, jobConfig, env, mainProject)
                packageDirectories = projectDescriptor.packageDirectories
                packageDirectories.each{ packageDirectory ->
                    packageDirectory.isUnpacked = (null == packageDirectory.versionNumber)
                    if ( packageDirectory.isUnpacked ) {
                        //SFDX project without package version
                        //Check if the package is for a mdap package directory
                        projectHasAnyUnpackagedDirectory = true
                        packageDirectory.isMdapiPrePackage = ( 'mdapi-pre' == packageDirectory.path)
                        if ( packageDirectory.isMdapiPrePackage ) {
                            mdapiPrePackage = packageDirectory
                        }
                        packageDirectory.isMdapiPostPackage = ( 'mdapi-post' == packageDirectory.path)
                        if ( packageDirectory.isMdapiPostPackage ) {
                            mdapiPostPackage = packageDirectory
                        }
                        packageDirectory.isMdapiPackage = ( packageDirectory.isMdapiPrePackage || packageDirectory.isMdapiPostPackage )
                    }
                }
                System.out.println('This project ' + (projectHasAnyUnpackagedDirectory ? 'contains a SFDX package directory that is not packaged' : 'does not contain a package directory that is not packaged'))
                System.out.println('This project ' + ((null != mdapiPrePackage) ? 'has a mdapi-pre package directory' : 'does not have a mdapi-pre package directory'))
                System.out.println('This project ' + ((null != mdapiPostPackage) ? 'has a mdapi-post package directory' : 'does not have a mdapi-post package directory'))

                configBranch = getConfigForToBranch(env.TO_BRANCH)
                org = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['sfdc']['org']

                Output.logLevel2Section('Logout from all orgs')
                SfdxCLI.logoutFromAllOrgs(ciConfig, jobConfig, env)

                hasDevHub = ( null != ciConfig['orgs']['DevHub'])
                System.out.println('This project ' + (hasDevHub ? 'uses a DevHub' : 'does not use a DevHub. Dependencies to packages are not supported'))

                if ( hasDevHub ) {
                    Output.logLevel2Section('Login into DevHub')
                    SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, FileTools.joinPath([env.ABSSOURCEDIR, mainProject]), 'DevHub')

                    Output.logLevel2Section('Check existing packages')
                    existingPackages = SfdxCLI.getPackages(ciConfig, jobConfig, env, FileTools.joinPath([env.ABSSOURCEDIR, mainProject]), devHubUserName)
                    packageDirectories.each{ packageDirectory ->
                        if ( !packageDirectory.isUnpacked ) {
                            //SFDX project with package version
                            //The package is or is not org-dependent - it doesn't matter here.
                            //Check information from the existing package in DevHub
                            projectHasAnyPackagedDirectory = true

                            Object existingPackage = existingPackages.get(packageDirectory.package)
                            if ( null != existingPackage ) {
                                System.out.println('Package for project directory ' + packageDirectory.package + ' is: ' + existingPackage)
                                packageDirectory.isOrgDependent = ('Yes' == existingPackage['IsOrgDependent'])
                                System.out.println('Package is' + (packageDirectory.isOrgDependent ? '' : ' not') + ' org-dependent')
                                if ( packageDirectory.isOrgDependent ) {
                                    projectHasAnyOrgDependentPackagedDirectory = true
                                }
                            }
                            else {
                                throw new RuntimeException('Package for project directory ' + packageDirectory.package + ' not found.')
                            }
                        }
                    }
                }

                System.out.println('This project ' + (projectHasAnyPackagedDirectory ? 'contains a SFDX package directory that is packaged' : 'does not contain a package directory that is packaged'))
                System.out.println('This project ' + (projectHasAnyOrgDependentPackagedDirectory ? 'contains a SFDX package directory that is packaged and org-dependent' : 'does not contain a package directory that is packaged and org-dependent'))

                //Login into org to be able to always create a delta deployment package
                Output.logLevel2Section('Login into org ' + org)
                SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, FileTools.joinPath([env.RELSOURCEDIR, mainProject]), org)
                String baseDir = FileTools.joinPath([env.ABSSOURCEDIR, mainProject])
                SfdxCLI.disableSourceTracking(ciConfig, jobConfig, env, baseDir, org)
            }
            catch(Exception err) {
                updateBuildStatus('FAILED', err.getMessage(), err)
                notifyUsers('FAILED', err.getMessage(), err)
                error(err.getMessage())
            }

            if ( env.ACTION == 'analyzepr' ) {
                String baseDir = FileTools.joinPath([env.ABSSOURCEDIR, mainProject])

                //Delete first all previous additional approval rules
                //They are re-created in case they are still needed
                Output.logLevel2Section('Remove existing additional approval rules')
                if ( null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance'] ) {
                    CI.deleteAdditionalApprovalRules(ciConfig, jobConfig, env, 'Confirm changes because of')
                }

                Output.logLevel2Section('Create SFDC delta deployment package for ' + org)

                //Create a delta deployment package and set the directories to use
                //for each package directory
                //The delta deployment package is for all package directories.
                //This is used to determine if a package must be created at all.
                try {
                    //Resulting delta deployment package exists afterwards in FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'delta-package', org, mainProject])
                    SfdxCLI.createDeltaDeploymentPackage(ciConfig, jobConfig, env, baseDir, org, env.VERSIONRANGE)
                    //File file = new File(FileTools.joinPath([env.ABSTEMPDIR, 'DeltaDeploymentPackage.zip']))
                    //if (file.exists()) {file.delete()}
                    //String sourceDir = FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'delta-package', org, mainProject])
                    //Zipper.zip(FileTools.joinPath([env.ABSTEMPDIR, 'DeltaDeploymentPackage.zip')
                    //      .workingDir(sourceDir)
                    //      .files(*['.'])
                }
                catch (err) {
                    updateBuildStatus('FAILED', err.getMessage(), err)
                    notifyUsers('FAILED', err.getMessage(), err)
                    error(err.getMessage())
                }

                setPackageDirectoryPathes(mainProject, packageDirectories, org)

                //Find out whether the package must be validated or not
                //Validation is needed if there are any changes contained in
                //the delta deployment package, or if there are changes
                //in a mdapi package.
                packageDirectories.each{ packageDirectory ->
                    if ( ! packageDirectory.isMdapiPackage ) {
                        packageDirectory.containsChanges =
                                ( ( mdapiPrePackage && mdapiPrePackage.containsChanges ) ||
                                  ( mdapiPostPackage && mdapiPostPackage.containsChanges ) ||
                                  new File(packageDirectory.absAnalyzeDir).exists() ||
                                  new File(FileTools.joinPath([packageDirectory.absBaseDir, 'destructiveChangesPre.xml'])).exists() ||
                                  new File(FileTools.joinPath([packageDirectory.absBaseDir, 'destructiveChangesPost.xml'])).exists() )
                    }
                }

                //Run static code analysis
                String outputFileVlAnalyze = 'validate-vl.txt'
                try {
                    List<String> analyzeDirs = []
                    packageDirectories.each{ packageDirectory ->
                        if (packageDirectory.containsChanges) {
                            analyzeDirs.push(packageDirectory.absAnalyzeDir)
                        }
                    }
                    if (0 < analyzeDirs.size() ) {
                        Output.logLevel2Section('Checkout PMD repository')
                        checkoutPmdRules()

                        String runDir = FileTools.joinPath([env.ABSTEMPDIR, 'delta-package', org, mainProject])
                        Output.logLevel2Section('Run static code analysis for ' + mainProject)
                        runStaticCodeAnalysis(mainProject, baseDir, runDir, analyzeDirs, 'pr')
                    }

                    ////SonarQube
                    //packageDirectories.each { packageDirectory ->
                    //    SonarQube.runStaticCodeAnalyzis4ApexSonar(ciConfig, jobConfig, env, env.SRC_REP_KEY, env.BUILD_NUMBER, env.FROM_BRANCH, env.FROM_HASH, env.TO_BRANCH, env.PR_ID, packageDirectory.absAnalyzeDir)
                    //}

                    //LWC tests should be executed only if there is a
                    //__tests__ folder inside a lwc folder in any of the delta
                    //deployment package directories. But as LWC tests
                    //cannot be deployed, they never exist in LWCs.
                    //Because that, check and use the full source.
                    boolean lwcFound = false
                    new File(baseDir).eachDirRecurse() { file->
                        if (('__tests__' == file.getName()) && (file.getAbsolutePath().replace('\\', '/').contains('/lwc/'))) {
                            lwcFound = true
                        }
                    }
                    if (lwcFound) {
                        Output.logLevel2Section("Run Lightning Web Component tests for ${mainProject} on full source because there is at least on LWC test.")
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
                        //Local Vlocity data are always validated on full source
                        Output.logLevel2Section('Run Vlocity local data validation for ' + org)
                        SfdxVlocityCLI.validateLocalData(ciConfig, jobConfig, env, FileTools.joinPath([env.ABSSOURCEDIR, vlocityProject]), org, FileTools.joinPath([env.ABSTEMPDIR, outputFileVlAnalyze]))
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
                }
                catch (err) {
                    updateBuildStatus('FAILED', err.getMessage(), err)
                    notifyUsers('FAILED', err.getMessage(), err)
                    error(err.getMessage())
                }
                finally {
                    if (new File(FileTools.joinPath([baseDir, 'coverage'])).exists()) {
                        Zipper.zip(FileTools.joinPath([env.ABSTEMPDIR, 'lwctestresults.zip']))
                              .workingDir(pwd())
                              .files(*[FileTools.joinPath([env.RELSOURCEDIR, mainProject, 'coverage'])])
                    }
                }

                //Validate the delta deployment package
                Output.logLevel2Section('Find test suite labels for the pull request')
                String tests = CI.getTestsFromPR(ciConfig, jobConfig, env)
                if ( null != tests ) {
                    jobConfig['TEST_LEVEL'] = "RunSpecifiedTests"
                    jobConfig['RUN_TESTS'] = tests
                    System.out.println("Found tests ${tests}. Use test level RunSpecifiedTests")
                }
                else {
                    System.out.println("No tests found. Do not set the test level parameter.")
                }

                Output.logLevel2Section('Validate packages')
                String outputFileDeployBaseName = 'validate'
                String outputFileDeploy = outputFileDeployBaseName + '-'
                String outputFileDeployExt = '.txt'
                String outputFileApexAnalyzeBaseName = 'apextests'
                String outputFileApexAnalyze = outputFileApexAnalyzeBaseName + '-'
                String outputFileApexExt = '.txt'
                try {
                    scratchOrgUserName = validatePackages(mainProject, packageDirectories, org, scratchOrgUserName, devHubUserName, tests, outputFileDeploy, outputFileDeployExt, outputFileApexAnalyze, outputFileApexExt)
                }
                catch (err) {
                    updateBuildStatus('FAILED', err.getMessage(), err)
                    notifyUsers('FAILED', err.getMessage(), err)
                    error(err.getMessage())
                }

                Output.logLevel2Section('Check whether approval is required')
                String approvalRequiredMessage = SfdxCLI.isApprovalRequired(ciConfig, jobConfig, env, configBranch, packageDirectories)
                if ( null != approvalRequiredMessage ) {
                    Output.logSuccess("Approval is required for this PR: " + approvalRequiredMessage)
                }
                else {
                    Output.logSuccess("Approval is not required for this PR.")
                }
                def requiredIssuesAvailable = checkRequiredIssues(configBranch, env.FROM_BRANCH, (null != approvalRequiredMessage))
                if ( ! requiredIssuesAvailable) {
                    updateBuildStatus('FAILED', 'Could not handle pull request ' + env.PR_ID + ' from ' + env.FROM_BRANCH + ' to ' + env.TO_BRANCH + " as it does not reference any required issue. Approval is ${(null != approvalRequiredMessage) ? '' : 'not '}required.", null)
                    notifyUsers('FAILED', 'Could not handle pull request ' + env.PR_ID + ' from ' + env.FROM_BRANCH + ' to ' + env.TO_BRANCH + " as it does not reference any required issue. Approval is ${(null != approvalRequiredMessage) ? '' : 'not '}required.", null)
                    error('Could not handle pull request ' + env.PR_ID + ' from ' + env.FROM_BRANCH + ' to ' + env.TO_BRANCH + " as it does not reference any required issue. Approval is ${(null != approvalRequiredMessage) ? '' : 'not '}required.")
                }

                boolean foundCodeAnalyzerViolations = false
                boolean foundToManyFailingTests = false
                boolean foundToManyCompareDifferences = false
                if ( null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance'] ) {
                    Output.logLevel2Section("Run compliance checks")

                    String failingSeverityName = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']['codeanalyzer-failingseverity']
                    boolean handleNewViolations = ( (null != ciConfig['codeanalyzer']['handlenewviolations']) && (true == ciConfig['codeanalyzer']['handlenewviolations']) ) ? true : false
                    String messagePart = (! handleNewViolations) ? '' : 'new '
                    if ( null != failingSeverityName ) {
                        Output.logLevel3Section("Check for ${messagePart}static code analysis violations")
                        //Check for number of violations or new violations
                        Boolean succeeded = CodeAnalyzer.checkNumberOfViolations(ciConfig, jobConfig, env, configBranch)
                        if ((null != succeeded) && (false == succeeded)) {
                            foundCodeAnalyzerViolations = true
                        }
                    }

                    if ( null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']['apextests-provider'] ) {
                        Output.logLevel3Section('Check for failing tests in the target org')
                        String testResultsFileName = 'apextestresults-from-latest-test-run.json'
                        String testResultsJsonPath = FileTools.joinPath([env.ABSTEMPDIR, testResultsFileName])
                        //Check for number of failing Apex tests in the target org
                        Boolean succeeded = CI.checkNumberOfFailingTests(ciConfig, jobConfig, env, configBranch, testResultsJsonPath)
                        if ((null != succeeded) && (false == succeeded)) {
                            foundToManyFailingTests = true
                        }
                    }

                    if ( null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']['compareorgbranch-provider'] ) {
                        Output.logLevel3Section('Check for compare org with branch results for the target org')
                        String compareResultsFileName = 'compareorgbranch-from-latest-compare-run.json'
                        String compareResultsJsonPath = FileTools.joinPath([env.ABSTEMPDIR, compareResultsFileName])
                        //Check for number of differences for the target org
                        Boolean succeeded = CI.checkNumberOfCompareOrgBranchDifferences(ciConfig, jobConfig, env, configBranch, compareResultsJsonPath)
                        if ((null != succeeded) && (false == succeeded)) {
                            foundToManyCompareDifferences = true
                        }
                    }

                    Output.logLevel3Section('Handle compliance check results')
                    if ( foundCodeAnalyzerViolations || foundToManyFailingTests || foundToManyCompareDifferences ) {
                        String approverNames = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']['approvers']
                        String title = 'Confirm changes because of'
                        String message = "Additional approval rule is required from ${approverNames} because of"
                        if ( foundCodeAnalyzerViolations ) {
                            title += " ${messagePart}Code Analyzer violations"
                            message += " ${messagePart}Code Analyzer violations"
                        }
                        if ( foundToManyFailingTests ) {
                            if ( foundCodeAnalyzerViolations ) {
                                title += " and"
                                message += " and"
                            }
                            title += " many failing Apex tests"
                            message += " many failing Apex tests"
                        }
                        if ( foundToManyCompareDifferences ) {
                            if ( foundCodeAnalyzerViolations || foundToManyFailingTests ) {
                                title += " and"
                                message += " and"
                            }
                            title += " many compare org with branch differences"
                            message += " many compare org with branch differences"
                        }
                        title += '.'
                        message += '.'
                        if ( null != approverNames ) {
                            //Add an additional approval rule
                            boolean added = CI.addApprovalRule(ciConfig, jobConfig, env, configBranch, title, approverNames)
                            if ( added ) {
                                //The additional approval rule has been created.
                                message += " Added a new approval rule before deploying these changes to ${org}."
                            }
                            else {
                                //The additional approval rule was already there.
                                message += " Created an approval rule before deploying these changes to ${org}."
                            }
                            Output.logWarn('Warning: ' + message)
                            CI.addPullRequestComment(ciConfig, jobConfig, env, env.PR_ID, message)
                        }
                        else {
                            //Do not let the job fail if no approvers are configured because
                            //there would be no way to fix the failing tests without
                            //a successful PR in the target org.
                            Output.logWarn("Warning: Could not find approvers in the ciconfig.json for repository ${env.SRC_REP_KEY} and config branch ${configBranch}. An additional approval rule could not be created.")
                        }
                    }
                    else {
                        Output.logSuccess('Compliance checks succeeded.')
                    }
                }

                //Skip approval if possible
                if ( (!foundCodeAnalyzerViolations) && (!foundToManyFailingTests) && (!foundToManyCompareDifferences) &&
                     (null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['skipapproval']) ) {
                    Output.logLevel2Section("Verify approval configuration")

                    if ( null == approvalRequiredMessage ) {
                        //Check whether an approval would be valid
                        //The automatic approval in CI should only happen if referenced issues have been approved.
                        if ( ServiceNow.checkApprovalStatusOfIssues(ciConfig, jobConfig, env, configBranch, env.FROM_BRANCH) ) {
                            Output.logSuccess("Approval is not required for this PR, and all referenced issues are also approved. Automatically approve this PR with only low-risk changes.")
                            CI.addPullRequestComment(ciConfig, jobConfig, env, env.PR_ID, "Approval is not required for this PR, and all referenced issues are also approved. Automatically approve this PR with only low-risk changes.")
                            CI.skipApproval(ciConfig, jobConfig, env)
                        }
                        else {
                            Output.logSuccess("Approval is not required for this PR, but there is at least one referenced issue that needs approval as well. Do not skip approval.")
                        }
                    }
                }
                
                updateBuildStatus('SUCCESS', null, null)
                notifyUsers('SUCCESS', null, null)
            }

            if ( env.ACTION == 'deploypr' ) {
                try {
                    //Check whether the approval is valid
                    //An approval might happen in CI, but referenced issues might have not been approved,
                    //and the approval is rejected in those cases.
                    if ( (!ServiceNow.checkApprovalStatusOfIssues(ciConfig, jobConfig, env, configBranch, env.FROM_BRANCH))) {
                        CI.resetApprovals(ciConfig, jobConfig, env, env.PR_ID)
                        throw new RuntimeException("There is at least one issue referenced in branch ${env.FROM_BRANCH} which is not yet approved. Because this, all approvals in the CI application have been removed and must happen again after all referenced issues have been approved.")
                    }

                    //Check compliance
                    if ( null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance'] ) {
                        Output.logLevel2Section('Check for failing tests in the target org')
                        String testResultsFileName = 'apextestresults-from-latest-test-run.json'
                        String testResultsJsonPath = FileTools.joinPath([env.ABSTEMPDIR, testResultsFileName])
                        //Check for number of failing Apex tests in the target org
                        //Warn if there are too many failing tests.
                        //This should only appear if the additional approval rule was approved.
                        Boolean succeeded = CI.checkNumberOfFailingTests(ciConfig, jobConfig, env, configBranch, testResultsJsonPath, false)
                        if ( (null != succeeded) && (false == succeeded) ) {
                            Output.logWarn("Warning: Deploy changes despite there are too many failing tests in the org.")
                        }

                        Output.logLevel2Section('Check for compare org with branch results for the target org')
                        String compareResultsFileName = 'compareorgbranch-from-latest-compare-run.json'
                        String compareResultsJsonPath = FileTools.joinPath([env.ABSTEMPDIR, compareResultsFileName])
                        //Check for number of org-branch differences in the target org
                        //Warn if there are too many differences.
                        //This should only appear if the additional approval rule was approved.
                        succeeded = CI.checkNumberOfCompareOrgBranchDifferences(ciConfig, jobConfig, env, configBranch, compareResultsJsonPath, false)
                        if ( (null != succeeded) && (false == succeeded) ) {
                            Output.logWarn("Warning: Deploy changes despite there are too many differences between org and branch.")
                        }
                    }

                    //Create a delta deployment package and set the directories to use
                    //for each package directory
                    //The delta deployment package is for all package directories.
                    //This is used to determine if a package must be created at all.
                    Output.logLevel2Section('Create SFDC delta deployment packages for ' + org)

                    //Resulting delta deployment package exists afterwards in FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'delta-package', org, mainProject])
                    SfdxCLI.createDeltaDeploymentPackage(ciConfig, jobConfig, env, FileTools.joinPath([env.ABSSOURCEDIR, mainProject]), org, env.VERSIONRANGE)
                    //zip(zipFile: FileTools.joinPath([env.ABSTEMPDIR, 'DeltaDeploymentPackage.zip'],
                    //    dir: FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'delta-package', org, mainProject]))
                    setPackageDirectoryPathes(mainProject, packageDirectories, org)
                    mainPackageTag = env.SRC_REP_KEY.toUpperCase() + '_' + timeStamp + '_BUILD'

                    //Find out whether the package must be deployed/installed or not
                    //Deployment/installation is needed if there are any changes contained in
                    //the delta deployment package, or if there are changes
                    //in a mdapi package.
                    packageDirectories.each { packageDirectory ->
                        if (!packageDirectory.isMdapiPackage) {
                            packageDirectory.containsChanges =
                                    ( ( mdapiPrePackage && mdapiPrePackage.containsChanges ) ||
                                      ( mdapiPostPackage && mdapiPostPackage.containsChanges ) ||
                                      new File(packageDirectory.absAnalyzeDir).exists() ||
                                      new File(FileTools.joinPath([packageDirectory.absBaseDir, 'destructiveChangesPre.xml'])).exists() ||
                                      new File(FileTools.joinPath([packageDirectory.absBaseDir, 'destructiveChangesPost.xml'])).exists() )
                        }
                    }

                    //Create a package version if needed
                    String tag = createPackageVersion(mainProject, packageDirectories, devHubUserName, existingPackages, timeStamp)
                    if ( null != tag ) {
                        mainPackageTag = tag
                    }

                    if (null != vlocityProject) {
                        Output.logLevel2Section('Create Vlocity delta deployment package')
                        vlocitySourceDir = SfdxVlocityCLI.createDeltaDeploymentPackage(ciConfig, jobConfig, env, env.ABSSOURCEDIR, vlocityProject, env.VERSIONRANGE)
                        //File file = new File(FileTools.joinPath([env.ABSTEMPDIR, 'VlocityDeltaDeploymentPackage.zip']))
                        //if (file.exists()) {file.delete()}
                        //Zipper.zip(FileTools.joinPath([env.ABSTEMPDIR, 'VlocityDeltaDeploymentPackage.zip']))
                        //      .workingDir(vlocitySourceDir)
                        //      .files(*['jobs', 'datapacks'])
                    }
                }
                catch (err) {
                    updateBuildStatus('FAILED', err.getMessage(), err)
                    notifyUsers('FAILED', err.getMessage(), err)
                    error(err.getMessage())
                }

                //Lock the target org to avoid trouble when multiple jobs try to
                //deploy, install or test in parallel
                //The same lock should happen in e.g. release installation job
                //noinspection GroovyConstantIfStatement
                if ( true ) { //lock('deploy' + org) {
                    //Deploy the delta deployment package
                    Output.logLevel2Section('Find test suite labels for the pull request')
                    String tests = CI.getTestsFromPR(ciConfig, jobConfig, env)
                    if ( null != tests ) {
                        jobConfig['TEST_LEVEL'] = "RunSpecifiedTests"
                        jobConfig['RUN_TESTS'] = tests
                        System.out.println("Found tests ${tests}. Use test level RunSpecifiedTests")
                    }
                    else {
                        System.out.println("No tests found. Do not set the test level parameter.")
                    }

                    String outputFileDeployBaseName = 'deploy'
                    String outputFileDeploy = outputFileDeployBaseName + '-'
                    String outputFileDeployExt = '.txt'
                    String outputFileVlDeploy = 'deployed-vl.txt'
                    try {
                        int numberOfUnpacked = 0
                        packageDirectories.each { packageDirectory ->
                            if (packageDirectory.isUnpacked) {
                                numberOfUnpacked++
                            }
                        }
                        if ( 0 <numberOfUnpacked ) {
                            Output.logLevel2Section('Deploy to org ' + org)
                            deployPackages(mainProject, packageDirectories, org, tests, outputFileDeploy, outputFileDeployExt)
                        }
                        
                        if (null != vlocityProject) {
                            if (new File(FileTools.joinPath([vlocitySourceDir, 'datapacks'])).exists()) {
                                Output.logLevel2Section('Deploy Vlocity delta deployment package to ' + org)
                                SfdxVlocityCLI.deployDeltaDeploymentPackage(ciConfig, jobConfig, env, vlocitySourceDir, org, FileTools.joinPath([env.ABSTEMPDIR, outputFileVlDeploy]))
                            } 
                            else {
                                System.out.println('Skip Vlocity deployment as there is nothing to deployment in ' + vlocitySourceDir)
                            }
                        }
                    }
                    catch (err) {
                        updateBuildStatus('FAILED', err.getMessage(), err)
                        notifyUsers('FAILED', err.getMessage(), err)
                        error(err.getMessage())
                    }
                }

                //Auto-merge the PR
                //This should happen as soon as the deployment resp.
                //package creation has been finished, independently
                //from results of later steps.
                CI.autoMerge(ciConfig, jobConfig, env)

                boolean previousStepFailed = false
                try {
                    //Because of the comments mentioned in next section,
                    //installing the package cannot be moved to
                    //FinishPRJob.
                    if ( ! previousStepFailed ) {
                        installPackages(mainProject, packageDirectories, org)
                        //tag(mainPackageTag.replace('_BUILD', '_INSTSUC'))
                    }
                }
                catch (err) {
                    updateBuildStatus('FAILED', err.getMessage(), err)
                    notifyUsers('FAILED', err.getMessage(), err)
                    //tag(mainPackageTag.replace('_BUILD', '_INSTERR'))
                    //error(err.getMessage())
                    Output.logError(message)
                    previousStepFailed = true
                }

                String outputFileApexDeploy = 'apextests.txt'
                try {
                    //Apex tests for packages without a package version
                    //are already executed during deployment.
                    //Apex tests for all other cases must be executed
                    //here.
                    //If this would be moved to FinishPRJob, there would be
                    //trouble with the order of job executions. Another
                    //PR job might exist in the queue, and the FinishPRJob
                    //would handle the same environment (org), so it would
                    //happen after the other PR job. But the other PR job
                    //might introduce changes, so another PR is finally
                    //tested than expected.
                    //What can happen is triggering the job in async mode
                    //and let the FinishPRJob check for the results, but
                    //executing tests in async mode does not work right now.
                    //For now, run the tests in sync mode despite they
                    //take some time and the PR remains open for this time.
                    if ( ! previousStepFailed ) {
                        runApexTests(mainProject, packageDirectories, org, outputFileApexDeploy)
                    }
                }
                catch (err) {
                    updateBuildStatus('FAILED', err.getMessage(), err)
                    notifyUsers('FAILED', err.getMessage(), err)
                    //tag(mainPackageTag.replace('_BUILD', '_APEXTESTERR'))
                    //error(err.getMessage())
                    Output.logError(message)
                    previousStepFailed = true
                }

                ////Commented out as regression tests are typically implemented differently
                ////or not at all.
                ////Also, this must be moved to FinishPRJob.
                //if ( null != regressionTestProject ) {
                //    Output.newLevel2Section('Run regression tests')
                //
                //    try {
                //        //Run regression tests
                //        Output.newLevel2Section('Run regression tests for ' + regressionTestProject)
                //        if ( ! 'prod'.equalsIgnoreCase(org) ) {
                //            Maven.runRegressionTests(ciConfig, jobConfig, env, env.ABSSOURCEDIR, org, regressionTestProject)
                //            tag(mainPackageTag.replace('_BUILD', '_REGRTESTSUC'))
                //        }
                //        else {
                //            System.out.println('Skip regression tests on ' + org)
                //        }
                //    }
                //    catch (err) {
                //        updateBuildStatus('FAILED', err.getMessage(), err)
                //        notifyUsers('FAILED', err.getMessage(), err)
                //        //tag(mainPackageTag.replace('_BUILD', '_REGRTESTERR'))
                //        error(err.getMessage())
                //    }
                //    finally {
                //        if (new File(FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'regressiontests'])).exists()) {
                //            File file = new File(FileTools.joinPath([env.ABSTEMPDIR, 'regressiontestresults.zip']))
                //            if (file.exists()) {file.delete()}
                //            Zipper.zip(FileTools.joinPath([env.ABSTEMPDIR, 'regressiontestresults.zip']))
                //                  .workingDir(FileTools.joinPath([env.ABSSOURCEDIR, 'temp', 'regressiontests']))
                //                  .exclude('**/MAVEN-target/classes/**')
                //                  .exclude('**/MAVEN-target/generated-sources/**')
                //                  .exclude('**/MAVEN-target/generated-test-sources/**')
                //                  .exclude('**/MAVEN-target/maven-status/**')
                //                  .exclude('**/MAVEN-target/test-classes/**')
                //                  .files(*['.'])
                //        }
                //    }
                //}

                try {
                    updateBuildStatus('SUCCESS', null, null)
                    notifyUsers('SUCCESS', null, null)
                }
                finally {
                    //Attach some information to the PR for the finish job
                    Output.logLevel2Section("Attach information for the finish job to the PR")
                    CI.attachFinishJobInfos(ciConfig, jobConfig, env, org, timeStamp, mainPackageTag)
                }
            }
        }
        finally {
            if ( null != scratchOrgUserName ) {
                SfdxCLI.deleteScratchOrg(ciConfig, jobConfig, env, FileTools.joinPath([env.ABSSOURCEDIR, mainProject]), scratchOrgUserName)
                //noinspection GroovyUnusedAssignment
                scratchOrgUserName = null
            }
            Output.logLevel1Section("Finished")
        }
    }
}