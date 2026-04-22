package com.sf.asfcitools

import groovy.json.JsonOutput
import groovy.json.JsonSlurper

import java.nio.charset.StandardCharsets
import java.util.regex.Matcher
import java.util.regex.Pattern
import java.util.stream.Collectors

class PullRequest {
    public String title
    public String id
    public Date creationDate
    public Date closeDate
    public String sourceBranch
    public String targetBranch

    public String toString() {
        String result = "$title ("
        if ( null != id ) {
            result += "${id}"
        }
        result += ")"
        return result
    }
}

class Branch {
    public String name
    public String lastCommitId
    public String lastCommitCreatorName
    public Date lastCommitDate

    String toString() {
        String result = "$name ("
        if ( null != lastCommitId ) {
            result += " ${lastCommitId}"
        }
        if ( null != lastCommitCreatorName ) {
            result += " ${lastCommitCreatorName}"
        }
        if ( null != lastCommitDate ) {
            result += " ${lastCommitDate.toString()}"
        }
        //if ( null != pullRequests ) {
        //    result += " ${pullRequests.size()}"
        //}
        result += ")"
        return result
    }
}

class CI {
    static private String existingNoteID = null

    /**
     * Adds an approval rule to a PR.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param configBranch
     * @param title
     * @param approverNames
     * @return true when the approval was extended, else false
     */
    static boolean addApprovalRule(ciConfig, jobConfig, Map<String, String> env, String configBranch, String title, String approverNames) {
        //Get all existing approval rules
        String method = 'GET'
        String apiUrl = "projects/${env.PROJECT_ID}/merge_requests/${env.PR_ID}/approval_rules"
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if ( null == response ) {
            throw new RuntimeException("Failed to get existing approval rules for PR ${env.PR_ID}")
        }

        JsonSlurper slurper = new JsonSlurper()
        Object approvalRules = slurper.parseText(response)
        String approvalRuleId = null
        approvalRules.each { approvalRule -> {
            if ( title == approvalRule["name"]) {
                approvalRuleId = approvalRule["id"]
            }
        }}
        if ( null != approvalRuleId ) {
            //The approval rule already exists, do not create it again
            return false
        }

        //Add the approval rule
        //This will fail for free GitLab versions. So do not configure compliance checks in that case.
        String ruleName = title.replaceAll(/\s/, '%20')
        method = 'POST'
        apiUrl = "projects/${env.PROJECT_ID}/merge_requests/${env.PR_ID}/approval_rules?name=${ruleName}&usernames=${approverNames}&approvals_required=1"
        response = executeRequest(ciConfig,
                                  method,
                                  apiUrl,
                                  env,
                                  null)
        if ( null == response ) {
            throw new RuntimeException("Failed to add additional approval rule for PR ${env.PR_ID} and approvers ${approverNames}")
        }
        return true
    }

    /**
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir can be null if containerId is not null
     * @param containerId null to determine the commit from the current repository using git command line. baseDir should be not null in that case.
     * @param versionRange
     * @return
     */
    static String addCommitsToVersionRange(ciConfig, jobConfig, Map<String, String> env, String baseDir, String containerId, String versionRange) {
        //If there is no version range, return an empty string
        if ( (null == versionRange) || (versionRange.trim().isEmpty()) ) {
            return '';
        }
        List<String> versionRanges = versionRange.split(/\s*[;,]\s*/)
        List<String> commitIdRanges = new ArrayList<>()
        for (versionRangePart in versionRanges ) {
            String fromVersion = null
            String toVersion = null
            String separator = null
            if ((-1 == versionRangePart.indexOf(' ')) && (-1 == versionRangePart.indexOf('..'))) {
                fromVersion = versionRangePart.trim()
            }
            else
            if (-1 !== versionRangePart.indexOf(' ')) {
                fromVersion = versionRangePart.substring(0, versionRangePart.indexOf(' ')).trim()
                toVersion = versionRangePart.substring(versionRangePart.indexOf(' ') + 1).trim()
                separator = ' '
            }
            else
            if (-1 !== versionRangePart.indexOf('..')) {
                fromVersion = versionRangePart.substring(0, versionRangePart.indexOf('..')).trim()
                toVersion = versionRangePart.substring(versionRangePart.indexOf('..') + 2).trim()
                separator = '..'
            }

            String fromCommit
            String toCommit

            if ( null != containerId ) {
                //This does not work for relative refs
                fromCommit = CI.getCommitIdForRef(ciConfig, jobConfig, env, containerId, fromVersion)
                toCommit = (null != toVersion) ? CI.getCommitIdForRef(ciConfig, jobConfig, env, containerId, toVersion) : null
            }
            else {
                //This should work for relative refs as well
                fromCommit = Git.getCommitIdForRef(ciConfig, jobConfig, env, baseDir, fromVersion)
                toCommit = (null != toVersion) ? Git.getCommitIdForRef(ciConfig, jobConfig, env, baseDir, toVersion) : null
            }

            if ( ((null != fromCommit) && ( fromVersion != fromCommit)) ||
                 ((null != toCommit)   && ( toVersion != toCommit))) {
                String commitIdRange = ''
                if (null != fromCommit) {
                    commitIdRange += fromCommit
                }
                if (null != separator) {
                    commitIdRange += separator
                }
                if (null != toCommit) {
                    commitIdRange += toCommit
                }
                if ( 0 < commitIdRange.length() ) {
                    commitIdRanges.add(commitIdRange)
                }
            }
        }
        String extendedVersionRange = versionRange
        if ( 0 < commitIdRanges.size() ) {
            extendedVersionRange += " ("
            boolean first = true
            commitIdRanges.forEach((commitIdRange) -> {
                if ( false == first ) {
                    extendedVersionRange += ","
                }
                first = false
                extendedVersionRange += commitIdRange
            })
            extendedVersionRange += ")"
        }
        return extendedVersionRange
    }

    /**
     * Add a comment to a PR
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param prId
     * @param comment
     */
    static void addPullRequestComment(ciConfig, jobConfig, Map<String, String> env, String prId, String comment) {
        String apiUrl = 'projects/' + env.PROJECT_ID + '/merge_requests/' + prId + '/notes'
        String bodyParam = 'body=' + URLEncoder.encode(comment, StandardCharsets.UTF_8.toString())
        executeRequest(ciConfig,
                       'POST',
                       apiUrl + '?' + bodyParam,
                       env,
                       null)
    }

    /**
     * Apply a tag to a commit
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param commit
     * @param tagName
     */
    static void applyTag(ciConfig, jobConfig, Map<String, String> env, String commit, String tagName) {
        String method = 'POST'
        String apiUrl = "projects/${env.PROJECT_ID}/repository/tags?tag_name=${tagName}&ref=${commit}"
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if ( null == response ) {
            throw new RuntimeException("Could not apply tag ${tagName} to commit ${commit}.")
        }
    }

    /**
     * Assigns validation deploy request ids to a PR.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param prId
     * @param validatedDeployRequestIds
     */
    static void assignValidatedDeployRequestIdsToPR(ciConfig, jobConfig, Map<String, String> env, String prId, List<String> validatedDeployRequestIds) {
        String messages = ''
        validatedDeployRequestIds.each { id ->
            if ( '' != messages ) {
                messages += '<br/>'
            }
            messages += id
        }

        messages = 'Validated deploy request Ids:<br/>' + messages

        String apiUrl = 'projects/' + env.PROJECT_ID + '/merge_requests/' + env.PR_ID + '/notes'
        String bodyParam = 'body=' + URLEncoder.encode(messages, StandardCharsets.UTF_8.toString())

        executeRequest(ciConfig,
                       'POST',
                       apiUrl + '?' + bodyParam,
                       env,
                       null)
    }

    /**
     * Add a not to the PR with some information that are required to later
     * execute the finish job. This is needed as not all information are
     * directly available in the PR.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param org
     * @param tag
     * @param timestamp
     */
    static void attachFinishJobInfos(ciConfig, jobConfig, Map<String, String> env, String org, String timestamp, String tag) {
        String messages = 'Finish job information:'
        //messages += "<br/>  ORG: ${org}"
        //messages += "<br/>  SRC_REP_KEY: ${env.SRC_REP_KEY}"
        messages += "<br/>  PR_TIMESTAMP: ${timestamp}"
        messages += "<br/>  PR_TAG: ${tag}"
        messages += "<br/>  DEPLOY_JOB_ID: ${env.JOB_ID}"

        String apiUrl = 'projects/' + env.PROJECT_ID + '/merge_requests/' + env.PR_ID + '/notes'
        String bodyParam = 'body=' + URLEncoder.encode(messages, StandardCharsets.UTF_8.toString())

        executeRequest(ciConfig,
                       'POST',
                       apiUrl + '?' + bodyParam,
                       env,
                       null)
    }

    /**
     * Set the PR to be automatically merged when the pipeline ends
     * @param ciConfig
     * @param jobConfig
     * @param env
     */
    static void autoMerge(ciConfig, jobConfig, Map<String, String> env) {
        Output.logLevel2Section('Configure automatic merge of the PR if pipeline succeeds')

        //Execute the request
        String method = 'PUT'
        String apiUrl = "projects/${env.PROJECT_ID}/merge_requests/${env.PR_ID}/merge?merge_when_pipeline_succeeds=true"
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env)
        if (null == response) {
            Output.logWarn("Warning: Could not set merge_when_pipeline_succeeds option to true for the PR " + env.PR_ID)
        }
    }

    /**
     * Check the number of differnces reported by compare org with branch jobs.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param configBranch
     * @param testResultsJsonPath
     * @param fail
     * @return null if not executed, false if check failed, true if everything is ok
     */
    static Boolean checkNumberOfCompareOrgBranchDifferences(ciConfig, jobConfig, Map<String, String> env, String configBranch, String compareResultsJsonPath, boolean fail = false) {
        Boolean result = null
        if (null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']) {
            String compareResultProvider = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']['compareorgbranch-provider']
            String artifactPath = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']['compareorgbranch-artifactpath']
            Object maxDifferences = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']['compareorgbranch-maxdifferences']

            if ((null != compareResultProvider) && (null != artifactPath) && (null != maxDifferences)) {
                if ( CI.retrieveArtifactFromLatestJob(ciConfig, jobConfig, env, env.PROJECT_ID, compareResultProvider, artifactPath, compareResultsJsonPath) ) {
                    File compareResultsFile = new File(compareResultsJsonPath)
                    JsonSlurper slurper = new JsonSlurper()
                    Object compareResults = slurper.parse(compareResultsFile)
                    List<String> messages = []
                    //Go through differences configured for each metadata type.
                    //A special metadata type'*' means to compare overall differences (rather than per metadata type).
                    maxDifferences.keySet().each(xmlName -> {
                        Object maxDifference = maxDifferences[xmlName]
                        ['added', 'changed', 'removed'].each(changeType -> {
                            Integer maxDifferenceForChangeType = maxDifference[changeType]
                            if ( null == maxDifferenceForChangeType ) {
                                maxDifferenceForChangeType = 0
                            }
                            Integer differenceForChangeType
                            if ( '*' == changeType ) {
                                differenceForChangeType =
                                    (null != compareResults['summary']) ?
                                        compareResults['summary'][changeType] :
                                        0
                            }
                            else {
                                differenceForChangeType =
                                    ((null != compareResults['summary-metadatatypes']) && (null != compareResults['summary-metadatatypes'][xmlName])) ?
                                        compareResults['summary-metadatatypes'][xmlName][changeType] :
                                        0
                            }
                            if ( null == differenceForChangeType ) {
                                differenceForChangeType = 0
                            }
                            if ( maxDifferenceForChangeType < differenceForChangeType) {
                                messages.push("There are ${differenceForChangeType} ${changeType} components for ${xmlName} metadata components, but no more than ${maxDifferenceForChangeType} are alloewd.")
                            }
                        })
                    })

                    if ( 0 < messages.size() ) {
                        String wholeMessage = messages.join(' ')
                        if ( 500 < wholeMessage.length() ) {
                            wholeMessage = wholeMessage.substring(0, 497) +'...'
                        }
                        if ( false == fail ) {
                            Output.logWarn("Warning: ${wholeMessage}")
                            result = false
                        }
                        else {
                            throw new RuntimeException(wholeMessage)
                        }
                    }
                    else {
                        result = true
                        Output.logSuccess("The number of differences tests reported by '${compareResultProvider}' in ${artifactPath} is less than or equal to the maximum numbers.")
                    }
                    if ( null != result) {
                        Map<String, String> failingTestsDetails = new HashMap<>()
                        failingTestsDetails.put('compareResultProvider', compareResultProvider.replaceAll("\\\\", "\\\\\\\\"))
                        String notificationKey = (result) ? 'ORBBRANCHCOMPARISONsuccess' : 'ORBBRANCHCOMPARISONfailed'
                        jobConfig[notificationKey] = failingTestsDetails
                    }
                }
                else {
                    Output.logWarn("Warning: Could not find latest successful or failing '${compareResultProvider}' job, or could not retrieve artifact ${artifactPath} in this job. Maybe the job artifacts have automatically been deleted.")
                }
            }
        }
        return result
    }

    /**
     * Check the number of failing tests reported by the "Run Apex tests job".
     * This helps to early identify if a merge request will be successfull.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param configBranch
     * @param testResultsJsonPath
     * @param fail
     * @return null if not executed, false if check failed, true if everything is ok
     */
    static Boolean checkNumberOfFailingTests(ciConfig, jobConfig, Map<String, String> env, String configBranch, String testResultsJsonPath, boolean fail = false) {
        Boolean result = null
        if ( null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance'] ) {
            String apexTestResultProvider = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']['apextests-provider']
            String artifactPath = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']['apextests-artifactpath']
            Integer maxFailingTests = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']['apextests-maxfailingtests']

            if ( (null != apexTestResultProvider) && (null != artifactPath) && (null != maxFailingTests) ) {
                //Retrieve the results of the Apex test run job
                if ( CI.retrieveArtifactFromLatestJob(ciConfig, jobConfig, env, env.PROJECT_ID, apexTestResultProvider, artifactPath, testResultsJsonPath) ) {
                    //Analyze the Apex test results
                    File testResultsFile = new File(testResultsJsonPath)
                    JsonSlurper slurper = new JsonSlurper()
                    Object testResults = slurper.parse(testResultsFile)
                    if ( (null != testResults['testsuite']) && (0 < testResults['testsuite'].size()) && (null != testResults['testsuite'][0]['properties']) ) {
                        Integer failingTests = null
                        testResults['testsuite'][0]['properties'].each(property -> {
                            if ( 'failing' == property['name'] ) {
                                //Seems that apextestresults.json contains an Integer, while
                                //apextestresults-R...-...-force-app.json contains a String
                                if ( property['value'] instanceof Integer ) {
                                    failingTests = property['value']
                                }
                                else {
                                    failingTests = Integer.parseInt(property['value'])
                                }
                            }
                        })
                        if ( null != failingTests ) {
                            if ( failingTests > maxFailingTests ) {
                                String message = "The job '${apexTestResultProvider}' reported in ${artifactPath} ${failingTests} failing Apex tests. To successfully merge, no more than ${maxFailingTests} failing tests are allowed. Consider please to fix first the Apex test errors."
                                if ( false == fail ) {
                                    Output.logWarn("Warning: ${message}")
                                    result = false
                                }
                                else {
                                    throw new RuntimeException(message)
                                }
                            }
                            else {
                                result = true
                                Output.logSuccess("The number of failing tests reported by '${apexTestResultProvider}' in ${artifactPath} is less than or equal to the maximum number of ${maxFailingTests}.")
                            }
                            if ( null != result) {
                                Map<String, String> failingTestsDetails = new HashMap<>()
                                failingTestsDetails.put('failingTests', failingTests.toString())
                                failingTestsDetails.put('maxFailingTests', maxFailingTests.toString())
                                failingTestsDetails.put('apexTestResultProvider', apexTestResultProvider.replaceAll("\\\\", "\\\\\\\\"))
                                String notificationKey = (result) ? 'FAILINGTESTSsuccess' : 'FAILINGTESTSfailed'
                                jobConfig[notificationKey] = failingTestsDetails
                            }
                        }
                        else {
                            Output.logWarn("Warning: Could not find the number of failing tests reported by '${apexTestResultProvider}' in ${artifactPath}")
                        }
                    }
                    else {
                        Output.logWarn("Warning: Could not find any test suite reported by '${apexTestResultProvider}' in ${artifactPath}")
                    }
                }
                else {
                    Output.logWarn("Warning: Could not find latest successful or failing '${apexTestResultProvider}' job, or could not retrieve artifact ${artifactPath} in this job. Maybe the job artifacts have automatically been deleted.")
                }
            }
        }
        return result
    }

    /**
     * Checks out the repository which will contain artifacts like log files.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repository
     * @param branch
     */
    static void checkoutArtifactRep(ciConfig, jobConfig, Map<String, String> env, String repository, String branch) {
        //Clone the repository and checkout the (newly created) branch
        String baseDirName = FileTools.joinPath([env.ABSTEMPDIR, 'artifactrep'])
        new File(baseDirName).mkdirs()
        Git.checkout(ciConfig, jobConfig, env, baseDirName, repository, branch)
    }

    /**
     * Checkout the backup repository
     * @param ciConfig
     * @param jobConfig
     * @param env
     */
    static void checkoutBackupRepository(ciConfig, jobConfig, Map<String, String> env) {
        String baseDirName = CI.getBackupRepositoryPath(env)
        File baseDir = new File(baseDirName)

        if ( baseDir.exists()) {
            System.out.println('Delete old backup rep folder ' + baseDirName)
            baseDir.deleteDir()
        }
        System.out.println('Create backup rep folder ' + baseDirName)
        baseDir.mkdirs()

        String repository = (String)ciConfig['repkeys']['backuprep']
        String branch = CI.getBackupBranchName(env.ORG)
        Git.checkout(ciConfig, jobConfig, env, baseDirName, repository, branch, true, 1)
    }

    /**
     * Checkout the release repository
     * @param ciConfig
     * @param jobConfig
     * @param env
     */
    static void checkoutReleaseRepository(ciConfig, jobConfig, Map<String, String> env) {
        String baseDirName = CI.getReleaseRepositoryPath(env)
        File baseDir = new File(baseDirName)

        if ( baseDir.exists()) {
            System.out.println('Delete old release rep folder ' + baseDirName)
            baseDir.deleteDir()
        }
        System.out.println('Create release rep folder ' + baseDirName)
        baseDir.mkdirs()

        String branch = ((null != env.TAG) && (!env.TAG.trim().isEmpty())) ? env.TAG.trim() : 'main'//'refs/heads/master'
        Git.checkout(ciConfig, jobConfig, env, baseDirName, (String)ciConfig['repkeys']['release']['releaserep'], branch)
    }

    /**
     * Checks out the source into the directory specified as baseDir and merges the feature branch.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDirName
     */
    static void checkoutSrcAndMerge(ciConfig, jobConfig, Map<String, String> env, String baseDirName) {
        //Get the pull request owner
        Output.logLevel3Section('Get the pull request author')
        Object responseJson = CI.getPR(ciConfig, jobConfig, env, env.PR_ID)
        String prAuthor = null
        if ( null != responseJson ) {
            prAuthor = responseJson['author']['username']
            System.out.println("Pull request author is ${prAuthor}")
        }

        //Run the git command
        Output.logLevel3Section('Run checkout and merge')
        Git.checkoutSrcAndMerge(ciConfig, jobConfig, env, baseDirName, prAuthor)
    }

    /**
     * Checkout the source repository
     * @param ciConfig
     * @param jobConfig
     * @param env
     */
    static void checkoutSrcRepository(ciConfig, jobConfig, Map<String, String> env) {
        String baseDirName = CI.getSrcRepositoryPath(env)
        String repository = (String)ciConfig['repkeys'][env.SRC_REP_KEY]['srcrep']
        String branch = env.BRANCH
        Git.checkoutSrc(ciConfig, jobConfig, env, baseDirName, repository, branch)
    }

    /**
     * Cherry-pick a commit into a branch
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param commit
     * @param branchName
     */
    static String cherryPick(ciConfig, jobConfig, Map<String, String> env, String commit, String branchName) {
        String method = 'POST'
        String apiUrl = "projects/${env.PROJECT_ID}/repository/commits/${commit}/cherry_pick"
        Map<String, String> params = new LinkedHashMap<>()
        params.put('branch', branchName)
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null,
                                         params,
                                         null,
                                         null)
        if ( null == response ) {
            Output.logError("Could not cherry-pick commit ${commit} into branch ${branchName}. This commit may already have been cherry-picked, or a more recent commit may have updated some of its content.")
        }
        return response
    }

    /**
     * Adds a comment to an issue
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param issue
     * @param comment
     */
    static void commentIssue(ciConfig, jobConfig, Map<String, String> env, Object issue, String comment) {
        String method = 'POST'
        String apiUrl = "projects/${env.PROJECT_ID}/issues/${issue['iid']}/notes"
        String bodyParam = 'body=' + URLEncoder.encode(comment, StandardCharsets.UTF_8.toString())

        executeRequest(ciConfig,
                       method,
                       apiUrl + '?' + bodyParam,
                       env,
                       null)
    }

    /**
     * Update a pull request
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param targetPRId
     * @param originalPR
     */
    static void convertPRToDraft(ciConfig, jobConfig, Map<String, String> env, String targetPRId, Object originalPR) {
        String title = originalPR['title']
        String method = 'PUT'
        String apiUrl = "projects/${env.PROJECT_ID}/merge_requests/${targetPRId}"
        Map<String, String> params = new LinkedHashMap<>()
        params.put('title', 'Draft: ' + title)

        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null,
                                         params,
                                         null,
                                         null)
        if ( null == response ) {
            throw new RuntimeException("Could not convert PR with title '${title}' to draft.")
        }
    }

    /**
     * Create a new branch
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repositoryKey
     * @param baseBranch
     * @param branchName
     */
    static void createBranch(ciConfig, jobConfig, Map<String, String> env, String repositoryKey, String baseBranch, String branchName) {
        String containerId = CI.getContainerId(ciConfig, jobConfig, env, repositoryKey)
        String method = 'POST'
        String apiUrl = "projects/${containerId}/repository/branches?branch=${branchName.replaceAll('/', '%2F')}&ref=${baseBranch}"
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if ( null == response ) {
            throw new RuntimeException("Could not create branch ${branchName} out of commit ${baseBranch}.")
        }
    }

    /**
     * Create a new pull request
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param title
     * @param description
     * @param sourceBranch
     * @param targetBranch
     * @param author
     * @param draft
     * @param originalPR
     * @return PR Id
     */
    static String createPR(ciConfig, jobConfig, Map<String, String> env, String title, String description, String sourceBranch, String targetBranch, String author, Boolean draft = null, Object originalPR) {
        String method = 'POST'
        String apiUrl = "projects/${env.PROJECT_ID}/merge_requests"
        Map<String, String> params = new LinkedHashMap<>()
        params.put('title', ((null != draft) && (true == draft)) ? 'Draft: ' + title : title)
        params.put('description', "Automatically generated PR on behalf of user with Id ${author}\n\n${description}")
        params.put('source_branch', sourceBranch)
        params.put('target_branch', targetBranch)
        params.put('assignee_id', author)
        if ( null != originalPR['force_remove_source_branch'] ) {
            params.put('remove_source_branch', originalPR['force_remove_source_branch'].toString())
        }
        if ( null != originalPR['squash'] ) {
            params.put('squash', originalPR['squash'].toString())
        }

        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null,
                                         params,
                                         null,
                                         null)
        if ( null == response ) {
            throw new RuntimeException("Could not create PR with title '${title}' from branch ${sourceBranch} to branch ${targetBranch}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object pr = slurper.parseText(response)
        return pr['iid']
    }

    /**
     * Removes all additional approval rules from a PR
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param ruleNamePrefix
     */
    static void deleteAdditionalApprovalRules(ciConfig, jobConfig, Map<String, String> env, String ruleNamePrefix) {
        //Get all existing approval rules
        String method = 'GET'
        String apiUrl = "projects/${env.PROJECT_ID}/merge_requests/${env.PR_ID}/approval_rules"
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if ( null == response ) {
            throw new RuntimeException("Failed to get existing approval rules for PR ${env.PR_ID}")
        }

        //Find those to delete
        JsonSlurper slurper = new JsonSlurper()
        Object approvalRules = slurper.parseText(response)
        List<String> approvalRuleIds = new ArrayList<>()
        approvalRules.each { approvalRule -> {
            String ruleName = approvalRule["name"]
            if ( ruleName.startsWith(ruleNamePrefix)) {
                approvalRuleIds.push(approvalRule["id"])
            }
        }}

        //Delete the approval rules
        //This will fail for free GitLab versions. So do not configure compliance checks in that case.
        approvalRuleIds.forEach(approvalRuleId -> {
            method = 'DELETE'
            apiUrl = "projects/${env.PROJECT_ID}/merge_requests/${env.PR_ID}/approval_rules/${approvalRuleId}"
            response = executeRequest(ciConfig,
                                      method,
                                      apiUrl,
                                      env,
                                      null)
            if ( null == response ) {
                throw new RuntimeException("Failed to delete additional approval rule for PR ${env.PR_ID} with Id ${approvalRuleId}")
            }
        })
    }

    /**
     * Delete a branch
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param branch
     * @return true for success
     */
    static boolean deleteBranch(ciConfig, jobConfig, Map<String, String> env, Branch branch) {
        return CI.deleteBranch(ciConfig, jobConfig, env, branch.name)
    }

    /**
     * Delete a branch
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param branchName
     * @return true for success
     */
    static boolean deleteBranch(ciConfig, jobConfig, Map<String, String> env, String branchName) {
        String method = 'DELETE'
        String name = branchName.replaceAll('/', '%2F')
        String apiUrl = "projects/${env.PROJECT_ID}/repository/branches/${name}"
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if (null == response) {
            Output.logWarn("Failed to delete branch ${branchName}")
            return false
        }
        return true
    }

    /**
     * Gets the job log
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param jobId
     * @param toDir
     * @param toFile
     * @return
     */
    static void downloadJobLog(ciConfig, jobConfig, Map<String, String> env, String jobId, String toDir, String toFile) {
        //GET /projects/:id/jobs/:job_id/trace
        String method = 'GET'
        String apiUrl = "projects/${env.PROJECT_ID}/jobs/${jobId}/trace"
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if ( null == response ) {
            throw new RuntimeException("Failed to get job ${jobId} log: ${response}")
        }

        File file = new File(FileTools.joinPath([toDir, "${toFile}.txt"]))
        file << response
    }

    /**
     * Echo CI configuration JSON
     * @param config
     */
    static void echoCIConfig(Object config) {
        System.out.println(config.toString())
    }

    /**
     * Export branches that will be deleted into different formats
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param reportPath
     * @param restPeriodDate
     * @param gracePeriodDate
     * @param branches2Report
     * @param branches2Delete
     * @param formats
     */
    static void exportBranchesToDelete(ciConfig, jobConfig, Map<String, String> env, String reportPath, Date restPeriodDate, Date gracePeriodDate, List<Branch> branches2Report, List<Branch> branches2Delete, String formats) {
        String[] formatList = formats.split(/\s*[,;]\s*/)
        if ( formatList.contains('text') ) {
            exportBranchesToDeleteText(ciConfig, jobConfig, env, reportPath, restPeriodDate, gracePeriodDate, branches2Report, branches2Delete)
        }
        if ( formatList.contains('csv') ) {
            exportBranchesToDeleteCSV(ciConfig, jobConfig, env, reportPath, restPeriodDate, gracePeriodDate, branches2Report, branches2Delete)
        }
        if ( formatList.contains('json') ) {
            exportBranchesToDeleteJson(ciConfig, jobConfig, env, reportPath, restPeriodDate, gracePeriodDate, branches2Report, branches2Delete)
        }
    }

    /**
     * Export branches that will be deleted into text format
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param reportPath
     * @param restPeriodDate
     * @param gracePeriodDate
     * @param branches2Report
     * @param branches2Delete
     */
    static void exportBranchesToDeleteText(ciConfig, jobConfig, Map<String, String> env, String reportPath, Date restPeriodDate, Date gracePeriodDate, List<Branch> branches2Report, List<Branch> branches2Delete) {
        File reportFile = new File(FileTools.joinPath([reportPath, 'branches2delete']) + '.txt')
        if ( reportFile.exists() ) {
            reportFile.delete()
        }
        reportFile << "Branching deletion report for ${env.SRC_REP_KEY}"
        reportFile << "\nRest period ended at ${restPeriodDate.toString()}"
        reportFile << "\nGrace period ended at ${gracePeriodDate.toString()}"

        if ( 0 < branches2Delete.size() ) {
            reportFile << "\n"
            reportFile << "\n${branches2Delete.size()} branches are deleted:"
            branches2Delete.each { branch ->
                reportFile << "\n  ${branch.name} (${branch.lastCommitCreatorName}, ${branch.lastCommitDate})"
            }
        }

        if ( 0 < branches2Report.size() ) {
            //Reported branches
            reportFile << "\n"
            reportFile << "\n${branches2Report.size()} branches which will be deleted soon:"
            branches2Report.each { branch ->
                reportFile << "\n  ${branch.name} (${branch.lastCommitCreatorName}, ${branch.lastCommitDate})"
            }
            reportFile << "\nCreate pull requests for these branches to avoid their deletion."
        }
    }

    /**
     * Export branches that will be deleted into CSV format
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param reportPath
     * @param restPeriodDate
     * @param gracePeriodDate
     * @param branches2Report
     * @param branches2Delete
     */
    static void exportBranchesToDeleteCSV(ciConfig, jobConfig, Map<String, String> env, String reportPath, Date restPeriodDate, Date gracePeriodDate, List<Branch> branches2Report, List<Branch> branches2Delete) {
        File reportFile = new File(FileTools.joinPath([reportPath, 'branches2delete']) + '.csv')
        if ( reportFile.exists() ) {
            reportFile.delete()
        }
        reportFile << "Branching deletion report for,${env.SRC_REP_KEY},,"
        reportFile << "\r\nRest period ended at,${restPeriodDate.toString()},,"
        reportFile << "\r\nGrace period ended at,${gracePeriodDate.toString()},,"

        if ( 0 < branches2Delete.size() ) {
            branches2Delete.each { branch ->
                reportFile << "\r\n${branch.name},${branch.lastCommitCreatorName},${branch.lastCommitDate},deleted"
            }
        }

        if ( 0 < branches2Report.size() ) {
            //Reported branches
            branches2Report.each { branch ->
                reportFile << "\r\n${branch.name},${branch.lastCommitCreatorName},${branch.lastCommitDate},will be deleted soon"
            }
        }
    }

    /**
     * Export branches that will be deleted into Json format
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param restPeriodDate
     * @param gracePeriodDate
     * @param reportPath
     * @param branches2Report
     * @param branches2Delete
     */
    static void exportBranchesToDeleteJson(ciConfig, jobConfig, Map<String, String> env, String reportPath, Date restPeriodDate, Date gracePeriodDate, List<Branch> branches2Report, List<Branch> branches2Delete) {
        File reportFile = new File(FileTools.joinPath([reportPath, 'branches2delete']) + '.json')
        if ( reportFile.exists() ) {
            reportFile.delete()
        }

        reportFile << "{"
        reportFile << "\"title\": \"Branching deletion report for ${env.SRC_REP_KEY}\","
        reportFile << "\"repository\": \"${env.SRC_REP_KEY}\","
        reportFile << "\"restPeriod\": \"${restPeriodDate.toString()}\","
        reportFile << "\"gracePeriod\": \"${gracePeriodDate.toString()}\","
        reportFile << "\"branchesToDelete\": ${JsonOutput.toJson(branches2Delete)},"
        reportFile << "\"branchesToReport\": ${JsonOutput.toJson(branches2Report)}"
        reportFile << "}"
    }

    /**
     * Searches for a ALM configuration for a specific action, org and checkonly
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param key
     * @return
     */
    private static Map findALMConfiguration(ciConfig, jobConfig, Map<String, String> env, String key) {
        HashMap<String, Object> actionConfig = null

        //Find the configuration for this pr or job event
        if ( (null != ciConfig['alm']) && (null != ciConfig['alm'][key]) && (null != ciConfig['alm'][key][env.ACTION]) ) {
            actionConfig = ciConfig['alm'][key][env.ACTION]
            System.out.println("Found ALM ${key} configuration for action ${env.ACTION}")
        }

        //From there, find the configuration for the org if it is existing
        if ( (null != actionConfig) && (null != jobConfig['ORG']) && (null != actionConfig[jobConfig['ORG']]) ) {
            actionConfig = actionConfig[jobConfig['ORG']]
            System.out.println("Found ALM ${key} configuration for org ${jobConfig['ORG']}")
        }

        //From there, find the configuration for CHECKONLY (exists for install)
        String checkOnly = env.CHECKONLY
        String checkOnlyKey = null
        if ((null != checkOnly) && (!checkOnly.trim().isEmpty()) && ('true' == checkOnly.toLowerCase())) {
            checkOnlyKey = 'on-checkonly'
        }
        else {
            checkOnlyKey = 'on-notcheckonly'
        }
        if ( (null != actionConfig) && (null != actionConfig[checkOnlyKey]) ) {
            actionConfig = actionConfig[checkOnlyKey]
            System.out.println("Found ALM ${key} configuration for key ${checkOnlyKey}")
        }

        return actionConfig
    }

    /**
     * Returns issue comments generated from notifications
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param issue
     * @return Issue comments generated from notifications
     */
    static Object generateIssueComments(ciConfig, jobConfig, Map<String, String> env, Object issue) {
        def escapeClosure = { text ->
            if ( null != text ) {
                String escapedMessage = text.replaceAll('"', '\'')
                escapedMessage = escapedMessage.replaceAll("\\\\", "\\\\\\\\")
                return escapedMessage
            }
            else {
                return text
            }
        }
        def titleFormatterClosure = { title ->
            return "**${title}:** "
        }
        def normalFormatterClosure = { text ->
            return text
        }
        def linkFormatterClosure = { name, url ->
            return "[${name}](${url})"
        }
        def lineClosure = {prefix, title, value ->
            if ( null == value ) {
                return "${prefix}${title}"
            }
            else {
                return "${prefix}${title}${value}"
            }
        }
        def sequenceClosure = {previous, current ->
            return "${previous}${current}"
        }
        String notifications = Notifications.generateNotificationsText(ciConfig,
                                                                      jobConfig,
                                                                      env,
                                                                      null,
                                                                      '&nbsp;',
                                                                      '',
                                                                      '<br/>',
                                                                      escapeClosure,
                                                                      titleFormatterClosure,
                                                                      normalFormatterClosure,
                                                                      linkFormatterClosure,
                                                                      lineClosure,
                                                                      sequenceClosure)
        return notifications
    }

    /**
     * Returns the base URL used to access rest services
     * @param ciConfig
     */
    static String getAPIBaseUrl(ciConfig) {
        String baseUrl = ciConfig['ci']['url_protocol']
        baseUrl += '://' + ciConfig['ci']['api_url_base']
        return baseUrl
    }

    /**
     * Returns the URL to access a repository (with .git)
     * @param repository
     */
    static String getAPIRepositoryName(String repository) {
        String repositoryName = repository + '.git'
        return repositoryName
    }

    /**
     * Returns the URL to access a repository
     * @param ciConfig
     * @param repository
     * @return
     */
    static String getAPIRepositoryUrl(ciConfig,
                                      repository) {
        String baseUrl = getAPIBaseUrl(ciConfig)
        String repositoryURL = baseUrl + '/' + repository
        return repositoryURL
    }

    /**
     * Returns the backup branch name
     * @param branchName
     */
    static String getBackupBranchName(String branchName) {
        return branchName.toLowerCase()
    }

    /**
     * Returns the backup repository path
     * @param env
     * @return
     */
    static String getBackupRepositoryPath(Map<String, String> env) {
        return FileTools.joinPath([env.ABSTEMPDIR, 'backuprep'])
    }

    /**
     * Gets a branch
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repositoryKey
     * @param branchName
     * @return branch object
     */
    static Object getBranch(ciConfig, jobConfig, Map<String, String> env, String repositoryKey, String branchName) {
        String containerId = CI.getContainerId(ciConfig, jobConfig, env, repositoryKey)
        String method = 'GET'
        String apiUrl = "projects/${containerId}/repository/branches/${branchName.replaceAll('/', '%2F')}"
        String response = executeRequest(ciConfig,
                                          method,
                                          apiUrl,
                                          env,
                                          null)
        if ( null == response ) {
            Output.logWarn("Could not get branch ${branchName}.")
        }
        return response
    }

    /**
     * Gets all branches
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repositoryKey
     * @return list of branches
     */
    static List<Branch> getBranches(ciConfig, jobConfig, Map<String, String> env, String repositoryKey) {
        String containerId = CI.getContainerId(ciConfig, jobConfig, env, repositoryKey)
        String method = 'GET'
        int perPage = 100
        int page = 1
        boolean more = true
        Integer numberOfPages = null
        List<Branch> branches = new ArrayList<>()
        while ( more ) {
            String apiUrl = "projects/${containerId}/repository/branches?per_page=${perPage}&page=${page}"
            Map<String, Object> responseHeaders = new HashMap<>()
            String response = executeRequest(ciConfig,
                                             method,
                                             apiUrl,
                                             env,
                                             null,
                                             null,
                                             responseHeaders,
                                             null)

            if (null != response) {
                JsonSlurper slurper = new JsonSlurper()
                Object responseJson = slurper.parseText(response.toString())
                //Handle response
                Object respondedBranches = responseJson
                if ( (null != respondedBranches) ) {
                    respondedBranches.each { respondedBranch ->
                        Branch branch = new Branch()
                        branch.name = respondedBranch['name']
                        branch.lastCommitId = respondedBranch['commit']['id']
                        branch.lastCommitCreatorName = respondedBranch['commit']['committer_name']

                        Date lastCommitDate = DateUtils.fixDateString(respondedBranch['commit']['committed_date'], 'yyyy-MM-dd HH:mm:ss.SSSZ')
                        branch.lastCommitDate = lastCommitDate
                        branches.add(branch)
                    }
                }
            }

            if ( null == numberOfPages ) {
                responseHeaders.keySet().forEach(key -> {
                    if ( ('X-Total-Pages' == key) || ('x-total-pages' == key) ) {
                        List<Object> values = responseHeaders.get(key)
                        if ( 0 < values.size() ) {
                            Object value = values.get(0)
                            numberOfPages = Integer.parseInt(value)
                        }
                    }
                })
            }
            more = (page < numberOfPages)
            page++
        }
        return branches
    }

    /**
     * Gets the commit Id from a ref using remote services.
     * This method does not work together with relative refs, because
     * what defines to which the ref is relative?
     * In ADO, e.g. a branch name is required, and in GitLab it finds
     * a commit Id, but simply takes the latest one from the repository
     * (without respecting a branch).
     * For install release, the base for a relative ref could be the tag variable,
     * but this is quite difficult to handle.
     * The tag variable could be itself HEAD (is that valid?), a tag, a commit
     * or a branch:
     * - Tag1
     *   The ref could contain ... which is the same as ...
     *   - HEAD                    Tag1
     *   - HEAD~2                  Tag1~2 (valid?)
     *   - Tag2                    Tag2
     *   - Tag2~2                  Tag2~2
     *   - Commit                  Commit
     * - Commit
     *   The ref could contain ... which is the same as ...
     *   - HEAD                    Commit
     *   - HEAD~2                  Commit~2 (valid?)
     *   - Tag2                    Tag2
     *   - Tag2~2                  Tag2~2
     *   - Commit                  Commit
     * - Branch
     *   The ref could contain ... which is the same as ...
     *   - HEAD                    HEAD of branch specified via Tag
     *   - HEAD~2                  (HEAD of branch specified via Tag)~2 (valid?)
     *   - Tag2                    Tag2
     *   - Tag2~2                  Tag2~2
     *   - Commit                  Commit
     * TODO: But how to find out if the tag variable contains a tag,
     * a commit or a branch using Rest API? This is open.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param containerId
     * @param ref string
     * @param type ref starts with filter (e.g. tags or heads f0r branches)
     * @return commit Id or null if ref is invalid
     */
    static String getCommitIdForRef(ciConfig, jobConfig, Map<String, String> env, String containerId, String ref, String type = null) {
        //Find commit Id in case it is a tag
        String method = 'GET'
        String ref_ = ref.replaceAll('/', '%2F')
        String apiUrl = "projects/${containerId}/repository/commits/${ref_}"
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if ( null != response ) {
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            String commitId = responseJson['id']
            return commitId
        }
        Output.logWarn("Warning: Could not get a commit Id for possibly invalid or relative ref ${ref} in container ${containerId}.")
        return null
    }

    /**
     * Gets a label for a ref using remote services.
     * The label contains either the commit Id, or in case the ref is a branch or tag the
     * the branch or tag, followed by the commit Id.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param containerId
     * @param ref string
     * @return commit Id or null if ref is invalid
     */
    static String getCommitLabelForRef(ciConfig, jobConfig, Map<String, String> env, String containerId, String ref) {
        String label = ref
        String commitId = CI.getCommitIdForRef(ciConfig, jobConfig, env, containerId, ref)
        if ( (null != commitId) && (ref != commitId) ) {
            label += " (${commitId})"
        }
        return label
    }

    /**
     * Returns the URL for a commit ref
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param commitId
     * return URl that links to a commit ref
     */
    static getCommitUrl(ciConfig, jobConfig, Map<String, String> env, String commitId) {
        String repository = ciConfig['repkeys'][env.SRC_REP_KEY]['srcrep']
        String repositoryUrl = getUIRepositoryUrl(ciConfig, repository)
        String commitUrl = repositoryUrl + '/-/commit/' + commitId
        return commitUrl
    }

    /**
     * Gets the container Id for a project name.
     * This is either a repository or a project.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param containerName
     * @return project Id
     */
    static String getContainerId(ciConfig, jobConfig, Map<String, String> env, String containerName) {
        String method = 'GET'
        String apiUrl = "projects?membership=true&simple=true&search=${containerName}"
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if ( null != response ) {
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            for ( def project in responseJson ) {
                if ( project['name'] == containerName ) {
                    return project['id']
                }
            }
        }
        return null
    }

    /**
     * Returns a date object from a string
     * @param
     * @return
     */
    static Date getDateFromString(String dateString) {
        Date date_ = DateUtils.fixDateString(dateString, "yyyy-MM-dd HH:mm:ssZ")
        return date_
    }

    /**
     * Returns all issues that are assigned to to PR.
     * As there is no better way it queries for all open stories, and afterwards
     * checkes for those issues that reference the PR.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param prID
     */
    static getIssuesForPR(ciConfig, jobConfig, Map<String, String> env, String prID) {
        List<Object> issues = null

        //Find all open issues
        String method = 'GET'
        String apiUrl = "projects/${env.PROJECT_ID}/issues?state=opened"
        String issuesResponse = executeRequest(ciConfig,
                                               method,
                                               apiUrl,
                                               env,
                                               null)
        if ( null != issuesResponse ) {
            JsonSlurper slurper = new JsonSlurper()
            Object issuesJson = slurper.parseText(issuesResponse.toString())
            for ( def issue in issuesJson ) {
                //Check if that issue references the PR
                String issuePRsApiUrl = "projects/${env.PROJECT_ID}/issues/${issue['iid']}/related_merge_requests"
                String issuePRResponse = executeRequest(ciConfig,
                                                        method,
                                                        issuePRsApiUrl,
                                                        env,
                                                        null)
                if ( null != issuePRResponse ) {
                    Object issuePRJson = slurper.parseText(issuePRResponse.toString())
                    for ( def issuePR in issuePRJson ) {
                        if ( prID == issuePR['iid'].toString() ) {
                            //This issue references this PR, so add it
                            //to the list of issues to return
                            if ( null == issues ) {
                                issues = new ArrayList<>()
                            }
                            issues.add(issue)
                        }
                    }
                }
            }
        }
        return issues
    }

    /**
     * Returns the requestor of the job
     * @param env
     * @return
     */
    static String getJobRequestor(Map<String, String> env) {
        return env.GITLAB_USER_EMAIL
    }

    /**
     * Gets all open PRs
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repositoryKey
     * @return
     */
    static List<PullRequest> getOpenPRs(ciConfig, jobConfig, Map<String, String> env, String repositoryKey) {
        String containerId = CI.getContainerId(ciConfig, jobConfig, env, repositoryKey)
        String method = 'GET'
        int perPage = 100
        int page = 1
        boolean more = true
        Integer numberOfPages = null
        List<PullRequest> pullRequests = new ArrayList<>()
        while ( more ) {
            String apiUrl = "projects/${containerId}/merge_requests?state=opened&per_page=${perPage}&page=${page}"
            Map<String, Object> responseHeaders = new HashMap<>()
            String response = executeRequest(ciConfig,
                                             method,
                                             apiUrl,
                                             env,
                                             null,
                                             null,
                                             responseHeaders,
                                             null)

            if (null != response) {
                JsonSlurper slurper = new JsonSlurper()
                Object responseJson = slurper.parseText(response.toString())
                //Handle response
                Object respondedPRs = responseJson
                if ( (null != respondedPRs) ) {
                    respondedPRs.each { respondedPR ->
                        PullRequest pr = new PullRequest()
                        pr.title = respondedPR['title']
                        pr.id = respondedPR['iid']
                        pr.creationDate = DateUtils.fixDateString(respondedPR['created_at'], 'yyyy-MM-dd HH:mm:ss.SSSZ')
                        if ( null != respondedPR['closed_at'] ) {
                            pr.closeDate = DateUtils.fixDateString(respondedPR['closed_at'], 'yyyy-MM-dd HH:mm:ss.SSSZ')
                        }
                        pr.sourceBranch = respondedPR['source_branch']
                        pr.targetBranch = respondedPR['target_branch']
                        pullRequests.add(pr)
                    }
                }
            }

            if ( null == numberOfPages ) {
                responseHeaders.keySet().forEach(key -> {
                    if ( ('X-Total-Pages' == key) || ('x-total-pages' == key) ) {
                        List<Object> values = responseHeaders.get(key)
                        if ( 0 < values.size() ) {
                            Object value = values.get(0)
                            numberOfPages = Integer.parseInt(value)
                        }
                    }
                })
            }
            more = (page < numberOfPages)
            page++
        }
        return pullRequests
    }

    /**
     * Returns the PR details
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param prId
     * @return the response as Json, or null if the request failed
     */
    static Object getPR(ciConfig, jobConfig, Map<String, String> env, String prId) {
        String method = 'GET'
        String apiUrl = 'projects/' + env.PROJECT_ID + '/merge_requests/' + prId
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if (null != response) {
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            return responseJson
        }
        else {
            return null
        }
    }

    /**
     * Returns the PR details.
     * If the PR does not yet have a merge commit, it polls until a merge commit is available.
     * The timeout is 1 minute.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param prId
     * @return the response as Json, or null if the request failed
     */
    static Object getPRWithMergeCommit(ciConfig, jobConfig, Map<String, String> env, String prId) {
        String method = 'GET'
        String apiUrl = 'projects/' + env.PROJECT_ID + '/merge_requests/' + prId
        String response = null
        Object responseJson = null
        String mergeCommit = null
        int pollInterval = 10
        int maxRetry = 6
        int retry = 0
        while ( (retry < maxRetry) && (null == mergeCommit) ) {
            response = executeRequest(ciConfig,
                                      method,
                                      apiUrl,
                                      env,
                                      null)
            if (null != response) {
                JsonSlurper slurper = new JsonSlurper()
                responseJson = slurper.parseText(response.toString())
                mergeCommit = responseJson['merge_commit_sha']
                if ( null == mergeCommit ) {
                    retry += 1
                    if ( retry < maxRetry ) {
                        sleep(pollInterval * 1000)
                    }
                }
            }
        }
        if ( null == mergeCommit ) {
            Output.logWarn("Warning: Could not find the merge commit for PR ${prId} despite polling one minute.")
        }
        return responseJson
    }

    /**
     * Returns the PR details
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param prId
     * @return the response as Json, or null if the request failed
     */
    static Map<String, String> getPRInfos(ciConfig, jobConfig, Map<String, String> env, Object responseJson) {
        Map<String, String> infos = new HashMap<>()
        infos.put('title', responseJson['title'])
        infos.put('description', responseJson['description'])
        infos.put('sourceBranch', responseJson['source_branch'])
        infos.put('targetBranch', responseJson['target_branch'])
        infos.put('mergeCommit', responseJson['merge_commit_sha'])
        infos.put('author', responseJson['author']['id'])
        return infos
    }

    /**
     * Returns the release repository path
     * @param env
     * @return
     */
    static String getReleaseRepositoryPath(Map<String, String> env) {
        return FileTools.joinPath([env.ABSTEMPDIR, 'releaserep'])
    }

    /**
     * Returns the credential to access a repository
     * @param ciConfig
     */
    static String getRepositoryCredential(ciConfig) {
        return ciConfig['git']['cred_name']
    }

    /**
     * Returns the source repository path
     * @param env
     * @return
     */
    static String getSrcRepositoryPath(Map<String, String> env) {
        return env.ABSSOURCEDIR
    }

    /**
     * Get a tag
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param tagName
     * @return
     */
    static Object getTag(ciConfig, jobConfig, Map<String, String> env, String tagName) {
        String method = 'GET'
        String apiUrl = "projects/${env.PROJECT_ID}/repository/tags/${tagName}"
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if ( null == response ) {
            Output.logWarn("Could not get tag ${tagName}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        return responseJson
    }

    /**
     * Returns the URL for a tag
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param tag
     * return URl that links to a commit ref
     */
    static getTagUrl(ciConfig, jobConfig, Map<String, String> env, String tag) {
        String repository = ciConfig['repkeys'][env.SRC_REP_KEY]['srcrep']
        String repositoryUrl = getUIRepositoryUrl(ciConfig, repository)
        String url = repositoryUrl + '/-/tags/' + tag
        return url
    }

    /**
     * Determines test suites and test classes from a pull request.
     * Test suites can be specified via labels with the "Test Suite:" prefix.
     * They can also be specified in the PR description in a line starting with TestSuites:.
     * Test classes can be specified in the PR description in a line starting with Tests:.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @return String with comma-separated list of test classes and suites. Test classes have
     * no extension, test suites have the extension .testSuite.
     */
    static String getTestsFromPR(ciConfig, jobConfig, Map<String, String> env) {
        //Get tests suites from PR labels
        Object responseJson = CI.getPR(ciConfig, jobConfig, env, env.PR_ID)
        List<String> testSuitesOrClasses = null
        if ( null != responseJson ) {
            if ( null != responseJson['labels'] ) {
                def labels = responseJson['labels']
                for ( def label in labels ) {
                    if ( label.toString().startsWith('TestSuite:') ){
                        String testSuite = label
                        testSuite = testSuite.replace('TestSuite:', '')
                        testSuite = testSuite.trim()
                        if ( null == testSuitesOrClasses ) {
                            testSuitesOrClasses = new ArrayList<String>()
                        }
                        testSuitesOrClasses.add(testSuite + '.testSuite')
                    }
                }
            }
            if ( null != responseJson['description'] ) {
                String description = responseJson['description']
                String[] lines = description.split(/\n/)
                for ( def line in lines ) {
                    line = line.trim()
                    if ( line.startsWith('TestSuites:') &&
                         ('TestSuites:'.length() < line.length()) ) {
                        String testSuites = line.substring(line.indexOf(':') + 1)
                        for ( def testSuite in testSuites.split(/\s*[,;]\s*/)) {
                            testSuite = testSuite.trim()
                            if ( ! testSuite.isEmpty() ) {
                                if ( null == testSuitesOrClasses ) {
                                    testSuitesOrClasses = new ArrayList<String>()
                                }
                                testSuitesOrClasses.add(testSuite + '.testSuite')
                            }
                        }
                    }
                    else
                    if ( line.startsWith('TestClasses:') &&
                         ('TestClasses:'.length() < line.length()) ) {
                        String testClasses = line.substring(line.indexOf(':') + 1)
                        for ( def testClass in testClasses.split(/\s*[,;]\s*/)) {
                            testClass = testClass.trim()
                            if ( ! testClass.isEmpty() ) {
                                if ( null == testSuitesOrClasses ) {
                                    testSuitesOrClasses = new ArrayList<String>()
                                }
                                testSuitesOrClasses.add(testClass)
                            }
                        }
                    }
                }
            }
        }

        String result = null
        if ( null != testSuitesOrClasses ) {
            result = testSuitesOrClasses.join(',')
        }
        return result
    }

    /**
     * Returns the base URL used for UI purposes
     * @param ciConfig
     */
    static String getUIBaseUrl(ciConfig) {
        String baseUrl = ciConfig['ci']['url_protocol']
        baseUrl += '://' + ciConfig['ci']['ui_url_base']
        return baseUrl
    }

    /**
     * Returns the URL to access a job artifact
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repository
     * @param artifact
     */
    static String getUIJobArtifactUrl(ciConfig,
                                      jobConfig,
                                      Map<String, String> env,
                                      String repository,
                                      String artifact) {
        String jobUrl = CI.getUIJobUrl(ciConfig, env, repository)
        jobUrl += '/artifacts/external_file/temp/' + artifact
        return jobUrl
    }

    /**
     * Returns the URL to access a job
     * @param ciConfig
     * @param env
     * @param repository
     */
    static String getUIJobUrl(ciConfig,
                              Map<String, String> env,
                              repository) {
        String repositoryUrl = env.CI_PROJECT_URL
        String jobUrl = repositoryUrl + '/-/jobs/' + env.JOB_ID
        return jobUrl
    }

    /**
     * Returns the URL to access a merge request
     * @param ciConfig
     * @param env
     * @param repository
     * @param prId
     */
    static String getUIPRUrl(ciConfig,
                             Map<String, String> env,
                             String repository,
                             String prId) {
        String repositoryUrl = getUIRepositoryUrl(ciConfig, repository)
        String prUrl = repositoryUrl + '/-/merge_requests/' + prId
        return prUrl
    }

    /**
     * Returns the URL to access a repository branch
     * @param ciConfig
     * @param repository
     * @param branch
     */
    static String getUIRepositoryBranchUrl(ciConfig,
                                           String repository,
                                           String branch) {
        String repositoryUrl = CI.getUIRepositoryUrl(ciConfig, repository)
        String branchUrl = repositoryUrl + '/-/tree/' + branch
        return branchUrl
    }

    /**
     * Returns the URL to access a repository (without .git)
     * @param repository
     */
    static String getUIRepositoryName(String repository) {
        String repositoryName = repository
        return repositoryName
    }

    /**
     * Returns the URL to access a repository
     * @param ciConfig
     * @param repository
     */
    static String getUIRepositoryUrl(ciConfig,
                                     repository) {
        String baseUrl = getUIBaseUrl(ciConfig)
        String repositoryUrl = baseUrl + '/' + CI.getUIRepositoryName(repository)
        return repositoryUrl
    }

    /**
     * Reads information required to finish a PR from its notes.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param prId
     * @return finishJobInfos
     */
    static HashMap<String, String> getFinishJobInformationFromPR(ciConfig, jobConfig, Map<String, String> env, String prId) {
        //Order is by date; oldest first.
        //Attention: this will only return
        //the first 50 comments, but that should
        //be fine here.
        String response = executeRequest(ciConfig,
                                         'GET',
                                         'projects/' + env.PROJECT_ID + '/merge_requests/' + prId + '/notes?sort=desc&order_by=updated_at&per_page=50',
                                         env,
                                         null)
        HashMap<String, String> finishJobInfos = null
        Pattern pattern = Pattern.compile('^\\s*(\\w+):\\s*(.*)\\s*$', Pattern.CASE_INSENSITIVE)
        if ( null != response ) {
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            //Find first comment with finish infos
            def comments = responseJson
            for ( def comment in comments ) {
                String commentText = comment['body']
                boolean sectionStarted = false
                commentText.split(/<br\/>/).each { line ->
                    if ( 'Finish job information:' == line ) {
                        sectionStarted = true
                        finishJobInfos = null
                    }
                    else
                    if ( true == sectionStarted ) {
                        Matcher matcher = line =~ pattern
                        if (true == matcher.find()) {
                            String key = matcher.group(1)
                            String value = matcher.group(2)

                            if ( null == finishJobInfos ) {
                                finishJobInfos = new HashMap()
                            }
                            finishJobInfos.put(key, value)
                        }
                        else {
                            sectionStarted = false
                        }
                    }
                }
                //Comments are sorted by date in descending order
                //Stop after the first id has been found
                if ( null != finishJobInfos ) {
                    break
                }
            }
        }

        return finishJobInfos
    }

    /**
     * Determines validated deploy request Ids from a PR.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param prId
     * @return validatedDeployRequestIds
     */
    static List<String> getValidatedDeployRequestIdsFromPR(ciConfig, jobConfig, Map<String, String> env, String prId) {
        //Order is by date; oldest first.
        //Attention: this will only return
        //the first 50 comments, but that should
        //be fine here.
        String response = executeRequest(ciConfig,
                                         'GET',
                                         'projects/' + env.PROJECT_ID + '/merge_requests/' + prId + '/notes?sort=desc&order_by=updated_at&per_page=50',
                                         env,
                                         null)
        List<String> validatedDeployRequestIds = null
        if ( null != response ) {
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            //Find first comment with deploy Ids
            def comments = responseJson
            for ( def comment in comments ) {
                String commentText = comment['body']
                boolean deployIdSectionStarted = false
                commentText.split(/<br\/>/).each { line ->
                    if ( 'Validated deploy request Ids:' == line ) {
                        deployIdSectionStarted = true
                        validatedDeployRequestIds = null
                    }
                    else
                    if ( true == deployIdSectionStarted ) {
                        if ( line =~ /^[\w\s_-]+[\\\/][\w\s_-]+[\\\/][\w\s_-]+:[a-zA-Z0-9]+$/ ) {
                            if ( null == validatedDeployRequestIds ) {
                                validatedDeployRequestIds = []
                            }
                            validatedDeployRequestIds.push(line)
                        }
                        else {
                            deployIdSectionStarted = false
                        }
                    }
                }
                //Comments are sorted by date in descending order
                //Stop after the first id has been found
                if ( null != validatedDeployRequestIds ) {
                    break
                }
            }
        }

        return validatedDeployRequestIds
    }

    /**
     * Handle a branch pushed event
     * @param ciConfig
     * @param jobConfig
     * @param env
     */
    static void handleBranchPushedEvent(ciConfig, jobConfig, Map<String, String> env) {
        //No need to add the branch to an issue as GitLab does this automatically
    }

    /**
     * Provides execution results in different locations depending on configuraiton
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repKey
     * @param configBranch
     * @param action
     * @param state
     * @param message
     * @param error
     * @return the commit Id if artifacts have been copied, otherwise null
     */
    static String handleExecutionResults(ciConfig, jobConfig, Map<String, String> env, String repKey, String configBranch, String action, String state, Object message, Object error) {
        String commitId = null
        if ( ( 'SUCCESS' == state ) || ( 'FAILED' == state ) ) {
            HashMap<String, Object> actionConfig = CI.findALMConfiguration(ciConfig, jobConfig, env, 'jobevents')
            if (null != actionConfig) {
                //From their, find if artifacts should be copied into a Git repository
                String jobKey = "on-${state.toLowerCase()}"
                String uploadKey = "${jobKey}-copyartifacts"
                if ( (null != actionConfig) && (null != actionConfig[uploadKey]) ) {

                    String artifactRep = (null != ciConfig['alm']) ? (String)ciConfig['alm']['artifactrep'] : null
                    if ( null != artifactRep ) {
                        String artifactRepKey = artifactRep.substring(artifactRep.lastIndexOf('/') + 1)
                        String org = (null != jobConfig['ORG']) ? jobConfig['ORG'] : 'org-independent'
                        String repBranch = "${env.ACTION}/${org}"
                        String baseDirName = FileTools.joinPath([env.ABSTEMPDIR, 'artifactrep'])

                        //Make sure the branch exists
                        Object branch = getBranch(ciConfig, jobConfig, env, artifactRepKey, repBranch)
                        if ( null == branch ) {
                            Output.logLevel2Section("Create branch ${repBranch} in artifact repository ${artifactRep}")
                            CI.createBranch(ciConfig, jobConfig, env, artifactRepKey, 'main', repBranch)
                        }

                        Output.logLevel2Section("Checkout artifact repository ${artifactRep} branch ${repBranch} and delete old content")
                        CI.checkoutArtifactRep(ciConfig, jobConfig, env, artifactRep, repBranch)
                        FileTools.deleteDir(baseDirName, Arrays.asList('.git', '.gitignore'))

                        //Download the job log into the repository
                        Output.logLevel2Section("Download job log for job with id ${env.JOB_ID}")
                        Output.logWarn("The job log will be uploaded up to this line.")
                        CI.downloadJobLog(ciConfig, jobConfig, env, env.JOB_ID, baseDirName, 'joblog')

                        //Handle job logs and artifacts
                        String tempDir = env.ABSTEMPDIR
                        if ('install' == env.ACTION) {
                            tempDir = CI.getReleaseRepositoryPath(env)
                            tempDir = FileTools.joinPath([tempDir, 'temp'])
                        }

                        String artifactPatterns = actionConfig[uploadKey]
                        System.out.println("Copy artifacts with pattern ${artifactPatterns} to artifact repository ${artifactRepKey} branch ${repBranch}")
                        if ((null != artifactPatterns) && (0 < artifactPatterns.trim().length())) {
                            for (String artifactPattern : artifactPatterns.split(/\s*[,;]\s*/) ) {
                                String pattern = artifactPattern.replaceAll(/\./, '\\.').replaceAll(/\*/, '.*').replaceAll(/\$/, '\\$')
                                new File(tempDir).eachFile() { file ->
                                    if (file.isFile() && file.getName().matches(pattern) ) {
                                        //System.out.println("Copy artifact from '${file.getAbsolutePath()}' to '${FileTools.joinPath([baseDirName, file.getName()])}'")
                                        FileTools.copyFile(file.getAbsolutePath(), FileTools.joinPath([baseDirName, file.getName()]))
                                    }
                                }
                            }
                        }

                        //Commit and push
                        String commitMessage = "Log files and artifacts for job ${env.JOB_ID}"
                        if ( null != env.PR_ID ) {
                            commitMessage += " and PR ${env.PR_ID}"
                        }
                        commitId = Git.commitAndPushIfChanged(ciConfig, jobConfig, env, baseDirName, artifactRep, repBranch, commitMessage)

                        //Add a comment to the PR about copied artifacts
                        if ( (null != commitId) && (null != env.PR_ID) ) {
                            String comment = 'The job log'
                            if ((null != artifactPatterns) && (0 < artifactPatterns.trim().length())) {
                                comment += " and artifacts matching to pattern ${artifactPatterns}"
                            }
                            comment += " are also stored in the artifacts repository ${artifactRep} in commit ${commitId}"
                            CI.addPullRequestComment(ciConfig, jobConfig, env, env.PR_ID, comment)
                        }
                    }
                }
            }
        }
        return commitId
    }

    /**
     * Handle a Job event (compareorgbranch, test)
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repKey
     * @param configBranch
     * @param action
     * @param state the new job state for the pull request (INPROGRESS, FAILED, SUCCESS)
     * @param message optional message or array of messages to attach to the current build
     * @param error optional error object
     */
    static void handleJobEvent(ciConfig, jobConfig, Map<String, String> env, String repKey, String configBranch, String action, String state, Object message, Object error) {
        //Cannot attach job details to an environment.
        CI.handleExecutionResults(ciConfig, jobConfig, env, repKey, configBranch, action, state, message, error)
    }

    /**
     * Handle a PR event (PR analyzed, PR deployed)
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repKey
     * @param configBranch
     * @param action
     * @param state the new job state for the pull request (INPROGRESS, FAILED, SUCCESS)
     * @param message optional message or array of messages to attach to the current build
     * @param error optional error object
     */
    static void handlePREvent(ciConfig, jobConfig, Map<String, String> env, String repKey, String configBranch, String action, String state, Object message, Object error) {
        if ( ( 'SUCCESS' == state ) || ( 'FAILED' == state ) ) {
            List<Object> issues = CI.getIssuesForPR(ciConfig, jobConfig, env, env.PR_ID)

            if ( null != issues ) {
                Output.logLevel2Section("Attach PR results to ${issues.size()} issues")
                for ( def issue in issues ) {
                    //No need to add the PR to an issue as GitLab does this automatically

                    //Attach PR event results to the issue
                    //For now, a comment is added.
                    //For a better implementation, fields for the results could be created in ADO and updated here.
                    Output.logLevel3Section("Attach PR ${env.PR_ID} results to issue ${issue['iid']}")
                    String comments = generateIssueComments(ciConfig, jobConfig, env, issue)
                    commentIssue(ciConfig, jobConfig, env, issue, comments)
                }
            }
        }

        CI.handleExecutionResults(ciConfig, jobConfig, env, repKey, configBranch, action, state, message, error)
    }

    /**
     * Keeps an artifact (does not remove it automatically after 30 days)
     * which is defined by the environment variables env.PROJECT_ID and env.JOB_ID
     * @param ciConfig
     * @param jobConfig
     * @param env
     */
    static void keepArtifacts(ciConfig, jobConfig, Map<String, String> env) {
        //POST /projects/:id/jobs/:job_id/artifacts/keep
        String method = 'POST'
        String apiUrl = "projects/${env.PROJECT_ID}/jobs/${env.JOB_ID}/artifacts/keep"
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if ( null == response ) {
            throw new RuntimeException("Failed to mark artifact of job ${env.CI_JOB_ID} to be keept: ${response}")
        }
    }

    /**
     * Loads CI configuration from ciConfig.json that resides in CITools repository root
     * @param configFilePath
     * @return json structure
     */
    static Object loadCIConfig(String configFilePath) {
        File file = new File(configFilePath)
        if (file.exists() && file.isFile()) {
            JsonSlurper slurper = new JsonSlurper()
            return slurper.parse(file)
        }
        else {
            throw new RuntimeException('Could not find file ' + configFilePath)
        }
    }

    /**
     * Reset all approvals of a pull request.
     * See https://docs.gitlab.com/api/merge_request_approvals/#reset-approvals-of-a-merge-request
     * The feature requires a project bot user.
     * A project bot user is created when a project access token is created. Unfortunately
     * this is unavailable in the free edition.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param prId
     */
    static void resetApprovals(ciConfig, jobConfig, Map<String, String> env, String prId) {
        if ( (null == ciConfig['ci']['edition']) ||
             ('free' != ciConfig['ci']['edition'].toString().toLowerCase())) {
            //Get all existing approval rules
            String method = 'PUT'
            String apiUrl = "projects/${env.PROJECT_ID}/merge_requests/${prId}/reset_approvals"
            String response = executeRequest(ciConfig,
                                             method,
                                             apiUrl,
                                             env)
            if (null == response) {
                throw new RuntimeException("Failed to reset existing approval rules of PR ${prId}")
            }
        }
        else {
            Output.logWarn("Warning: Could not reset approvals of PR ${prId} as this feature works only in paid subscriptions. Remove your approval manually and re-approve.")
        }
    }

    /**
     * Retrieve artifact
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param projectId
     * @param jobId
     * @param artifactPath
     * @param targetFileName
     * @param true for success
     */
    @SuppressWarnings('unused')
    static boolean retrieveArtifact(ciConfig, jobConfig, Map<String, String> env, String projectId, String jobId, String artifactPath, String targetFileName) {
        String method = 'GET'
        String apiUrl = 'projects/' + projectId + '/jobs/' + jobId + '/artifacts/' + artifactPath
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if ( null != response ) {
            File targetFile = new File(targetFileName)
            targetFile << response.toString()
            return true
        }
        else {
            return false
        }
    }

    /**
     * Retrieve an artifact from the latest job execution.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param projectId
     * @param jobName
     * @param artifactPath
     * @param targetFileName
     * @return true if successful
     */
    static boolean retrieveArtifactFromLatestJob(ciConfig, jobConfig, Map<String, String> env, String projectId, String jobName, String artifactPath, String targetFileName) {
        //Get all schedules
        String method = 'GET'
        String apiUrl = 'projects/' + projectId + '/pipeline_schedules?per_page=100'
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null)
        if ( null == response ) {
            throw new RuntimeException("Failed to get pipeline schedules in project ${projectId}")
        }

        //Search for the schedule with a specific name
        JsonSlurper slurper = new JsonSlurper()
        Object schedules = slurper.parseText(response)
        String scheduleId = null
        schedules.each { schedule -> {
            if ( jobName == schedule["description"]) {
                scheduleId = schedule["id"]
            }
        }}
        if ( null == scheduleId ) {
            throw new RuntimeException("Could not find pipeline schedules in project ${projectId} with name ${jobName}")
        }

        //Find the number of entry, and than get last 100 pipelines
        Integer perPage = 1
        method = 'GET'
        apiUrl = "projects/${projectId}/pipeline_schedules/${scheduleId}/pipelines?per_page=" + perPage
        Map<String, Object> responseHeaders = new HashMap<>()
        Integer numberOfPages = null
        response = executeRequest(ciConfig,
                                  method,
                                  apiUrl,
                                  env,
                                  null,
                                  null,
                                  responseHeaders,
                                  null)
        if (null == response) {
            throw new RuntimeException("Failed to get number of pipelines for schedule id ${scheduleId}")
        }
        responseHeaders.keySet().forEach(key -> {
            if ( ('X-Total' == key) || ('x-total' == key) ) {
                List<Object> values = responseHeaders.get(key)
                if ( 0 < values.size() ) {
                    Object value = values.get(0)
                    numberOfPages = Integer.parseInt(value)
                }
            }
        })
        if (null == numberOfPages) {
            throw new RuntimeException("Failed to get number of pipelines from response header for schedule id ${scheduleId}")
        }

        //Find the latest pipeline for this schedule which has a status of success or failed
        boolean found = false
        Integer page = numberOfPages
        method = 'GET'
        apiUrl = "projects/${projectId}/pipeline_schedules/${scheduleId}/pipelines?per_page=1&page=" + page
        Long lastestPipelineId = null
        while ( ! found ) {
            response = executeRequest(ciConfig,
                                      method,
                                      apiUrl,
                                      env)
            if (null == response) {
                throw new RuntimeException("Failed to get latest pipeline schedules for schedule id ${scheduleId}")
            }
            Object pipelines = slurper.parseText(response)
            String status = pipelines[0]["status"]
            if ( ('success' == status) || ('failed' == status) ) {
                lastestPipelineId = pipelines[0]["id"]
                found = true
            }
            else {
                page -= 1
                if ( 0 == page) {
                    throw new RuntimeException("Could not find any successful or failed pipeline for schedule id ${scheduleId}")
                }
            }
        }
        if ( null == lastestPipelineId ) {
            return false
        }

        //Get jobs for this pipeline
        method = 'GET'
        apiUrl = "projects/${projectId}/pipelines/${lastestPipelineId}/jobs"
        response = executeRequest(ciConfig,
                                  method,
                                  apiUrl,
                                  env)
        if ( null == response ) {
            throw new RuntimeException("Failed to get jobs for pipeline id ${lastestPipelineId}")
        }

        //Get the job from all jobs
        //Right now only one job is expected in the list of jobs
        Object jobDetails = slurper.parseText(response)
        if ( null == jobDetails ) {
            return false
        }
        if ( 0 == jobDetails.size() ) {
            return false
        }
        String jobId = jobDetails[0]["id"]

        //Retrieve the artifact
        return retrieveArtifact(ciConfig, jobConfig, env, projectId, jobId, artifactPath, targetFileName)
    }

    /**
     * Searches for a pull request
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param sourceBranch
     * @param targetBranch
     * @param open true to search only for open PRs
     * @return
     */
    static String searchForPR(ciConfig, jobConfig, Map<String, String> env, String sourceBranch, String targetBranch, boolean open = true) {
        String method = 'GET'
        String apiUrl = "projects/${env.PROJECT_ID}/merge_requests"
        apiUrl += (open) ? '?state=opened' : '?state=all'
        apiUrl += '&source_branch=' + sourceBranch.replaceAll('/', '%2F')
        apiUrl += '&target_branch=' + targetBranch.replaceAll('/', '%2F')
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env)
        if ( null == response ) {
            throw new RuntimeException("Could not find PR for source branch ${sourceBranch} and target branch ${targetBranch}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object prs = slurper.parseText(response)
        if (0 == prs.size() ) {
            return null
        }
        if (1 < prs.size() ) {
            Output.logWarn("Warning. Found multiple PRs for source branch ${sourceBranch} and target branch ${targetBranch} with open state=${open}. Continue with the first one.")
        }
        return prs[0]['iid']
    }

    /**
     * Skips the approval of a pull request.
     * Depending on the CI tool, it automatically approves the pull request, converts the approval to
     * be optionally, or is doing any other change to  make the approval no longer required.
     * @param ciConfig
     * @param jobConfig
     * @param env
     */
    static void skipApproval(ciConfig, jobConfig, Map<String, String> env) {
        Output.logLevel3Section("Approve the PR as ${env.GITLAB_USER_LOGIN}")

        //The following will automatically trigger the deploy job if there is no other approval.
        //The build user must be a valid approver.
        String method = 'POST'
        String apiUrl = "projects/${env.PROJECT_ID}/merge_requests/${env.PR_ID}/approve"
        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl,
                                         env,
                                         null,
                                         null,
                                         null,
                                         env.CI_AUTO_APPROVER_CRED_TOKEN)
        if ( null == response ) {
            throw new RuntimeException("Failed to add an automatic review for the current user ${env.GITLAB_USER_LOGIN} to PR ${env.PR_ID}.")
        }
    }

    /**
     * Updates status of the current pull request job
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param configBranch
     * @param state
     * @param message
     * @param error
     */
    @SuppressWarnings('unused')
    static updatePRBuildStatus(ciConfig, jobConfig, Map<String, String> env, String configBranch, String state, String message, Object error) {

        String logMessages = '\n'
        String sendMessages = ''
        String msg
        List<AnsiControlCharacter> controlCharacters
        if ('INPROGRESS' == state) {
            msg = "Execute ${env.ACTION} job"
            controlCharacters = [AnsiControlCharacter.Black, AnsiControlCharacter.Bold]
            sendMessages = "Execute **${env.ACTION}** job"
        }
        else
        if ('SUCCESS' == state) {
            String successWarning = jobConfig['SUCCESSWARNING']
            if ( null == successWarning ) {
                msg = "Successfully executed ${env.ACTION} job"
                controlCharacters = [AnsiControlCharacter.Green, AnsiControlCharacter.Bold]
                sendMessages = "**Successfully** executed **${env.ACTION}** job"
            }
            else{
                msg = "Successfully executed ${env.ACTION} job, but with warnings."
                controlCharacters = [AnsiControlCharacter.Brown, AnsiControlCharacter.Bold]
                sendMessages = "**Successfully** executed **${env.ACTION}** job, but with warnings."
            }
        }
        else
        if ('FAILED' == state) {
            msg = "Failed executing ${env.ACTION} job"
            controlCharacters = [AnsiControlCharacter.Red, AnsiControlCharacter.Bold]
            sendMessages = "**Failed** executing **${env.ACTION}** job"
        }
        String prePostLine = Output.chalk("=".repeat(msg.length()), controlCharacters)
        logMessages += prePostLine + "\n"
            logMessages += Output.chalk(msg, controlCharacters)

        if (null != message) {
            if (0 < logMessages.length()) {
                logMessages += '\n'
                sendMessages += '<br/>'
            }
            logMessages += '  ' + message.toString()
            sendMessages += message.toString()
        }

        if (null != error) {
            if (0 < logMessages.length()) {
                logMessages += '\n'
                sendMessages += '<br/>'
            }
            logMessages += '  ' + error.toString()
            sendMessages += error.toString()
        }

        def logEscapeClosure = { text ->
            return text
        }
        def logTitleFormatterClosure = { title ->
            return Output.chalk("${title}: ", [AnsiControlCharacter.Bold])
        }
        def logNormalFormatterClosure = { text ->
            return text
        }
        def logLinkFormatterClosure = { name, url ->
            return "${name} (${url})"
        }
        def logLineClosure = {prefix, title, value ->
            if ( null == value ) {
                return "${prefix}${title}"
            }
            else {
                return "${prefix}${title}${value}"
            }
        }
        def logSequenceClosure = {previous, current ->
            return "${previous}${current}"
        }
        String notifications = Notifications.generateNotificationsText(ciConfig,
                                                                       jobConfig,
                                                                       env,
                                                                       null,
                                                                       ' ',
                                                                       '  ',
                                                                       '\n',
                                                                       logEscapeClosure,
                                                                       logTitleFormatterClosure,
                                                                       logNormalFormatterClosure,
                                                                       logLinkFormatterClosure,
                                                                       logLineClosure,
                                                                       logSequenceClosure)
        logMessages += "\n\n" + notifications
        logMessages += "\n" + prePostLine
        //Print job log messages
        System.out.println(logMessages)

        def sendEscapeClosure = logEscapeClosure
        def sendTitleFormatterClosure = { title ->
            return "**${title}:** "
        }
        def sendNormalFormatterClosure = logNormalFormatterClosure
        def sendLinkFormatterClosure = { name, url ->
            return "[${name}](${url})"
        }
        def sendLineClosure = logLineClosure
        def sendSequenceClosure = logSequenceClosure

        notifications = Notifications.generateNotificationsText(ciConfig,
                                                                jobConfig,
                                                                env,
                                                                null,
                                                                '&nbsp;',
                                                                '',
                                                                '<br/>',
                                                                sendEscapeClosure,
                                                                sendTitleFormatterClosure,
                                                                sendNormalFormatterClosure,
                                                                sendLinkFormatterClosure,
                                                                sendLineClosure,
                                                                sendSequenceClosure)
        sendMessages += "\n\n" + notifications

        //Send CI message
        String method = null
        String apiUrl = 'projects/' + env.PROJECT_ID + '/merge_requests/' + env.PR_ID + '/notes'
        if (null == existingNoteID) {
            method = 'POST'
            //url += ''
        }
        else {
            method = 'PUT'
            apiUrl += '/' + existingNoteID
        }
        String bodyParam = 'body=' + URLEncoder.encode(sendMessages, StandardCharsets.UTF_8.toString())

        String response = executeRequest(ciConfig,
                                         method,
                                         apiUrl + '?' + bodyParam,
                                         env,
                                         null)
        if ( null != response ) {
            JsonSlurper slurper = new JsonSlurper()
            Object rObj = slurper.parseText(response.toString())
            existingNoteID = rObj.id
        }
    }

    /**
     * Updates status of the current job
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repKey
     * @param configBranch
     * @param state
     * @param message
     * @param error
     */
    @SuppressWarnings('unused')
    static updateBuildStatus(ciConfig, jobConfig, Map<String, String> env, String repKey, String configBranch, String state, String message, Object error) {
        if ( ('SUCCESS' == state) || ('FAILED' == state) ) {
            String logMessages = '\n'
            String msg
            List<AnsiControlCharacter> controlCharacters
            if ('SUCCESS' == state) {
                String successWarning = jobConfig['SUCCESSWARNING']
                if ( null == successWarning ) {
                    msg = "Successfully executed ${env.ACTION} job"
                    controlCharacters = [AnsiControlCharacter.Green, AnsiControlCharacter.Bold]
                }
                else {
                    msg = "Successfully executed ${env.ACTION} job, but with warnings."
                    controlCharacters = [AnsiControlCharacter.Brown, AnsiControlCharacter.Bold]
                }
            }
            else
            /*if ('FAILED' == state)*/ {
                msg = "Failed executing ${env.ACTION} job"
                controlCharacters = [AnsiControlCharacter.Red, AnsiControlCharacter.Bold]
            }
            String prePostLine = Output.chalk("=".repeat(msg.length()), controlCharacters)
            logMessages += prePostLine + "\n"
            logMessages += Output.chalk(msg, controlCharacters)

            if (null != message) {
                if (0 < logMessages.length()) {
                    logMessages += '\n'
                }
                logMessages += '  ' + message.toString()
            }

            if (null != error) {
                if (0 < logMessages.length()) {
                    logMessages += '\n'
                }
                logMessages += '  ' + error.toString()
            }

            def logEscapeClosure = { text ->
                return text
            }
            def logTitleFormatterClosure = { title ->
                return Output.chalk("${title}: ", [AnsiControlCharacter.Bold])
            }
            def logNormalFormatterClosure = { text ->
                return text
            }
            def logLinkFormatterClosure = { name, url ->
                return "${name} (${url})"
            }
            def logLineClosure = {prefix, title, value ->
                if ( null == value ) {
                    return "${prefix}${title}"
                }
                else {
                    return "${prefix}${title}${value}"
                }
            }
            def sequenceClosure = {previous, current ->
                return "${previous}${current}"
            }
            String notifications = Notifications.generateNotificationsText(ciConfig,
                                                                           jobConfig,
                                                                           env,
                                                                           null,
                                                                           ' ',
                                                                           '  ',
                                                                           '\n',
                                                                           logEscapeClosure,
                                                                           logTitleFormatterClosure,
                                                                           logNormalFormatterClosure,
                                                                           logLinkFormatterClosure,
                                                                           logLineClosure,
                                                                           sequenceClosure)
            logMessages += "\n\n" + notifications
            logMessages += "\n" + prePostLine

            //Print job log messages
            System.out.println(logMessages)
        }
    }

    /**
     * Executes Get, Post and Patch rest requests
     * @param ciConfig
     * @param method
     * @param url
     * @param env
     * @param bodyJson
     * @param params
     * @param responseHeaders
     * @param autoApproverToken
     * @return response
     */
    private static String executeRequest(ciConfig, String method, String url, Map<String, String> env, String bodyJson = null, Map<String, String> params = null, Map<String, Object> responseHeaders = null, String autoApproverToken = null) {
        String baseUrl = CI.getAPIBaseUrl(ciConfig)

        //Add comment with error message
        String completeURL = baseUrl + '/' + url
        System.out.println(method + ' completeURL: ' + completeURL)

        HttpURLConnection con = (HttpURLConnection) new URL(completeURL).openConnection()
        //Avoid error "Invalid HTTP method: PATCH"
        //See https://stackoverflow.com/questions/25163131/httpurlconnection-invalid-http-method-patch
        con.setRequestMethod(('PATCH' != method) ? method : 'POST')
        if ( 'PATCH' == method ) {
            con.setRequestProperty("X-HTTP-Method-Override", method)
        }
        if ( 'PUT' == method ) {
            (null != bodyJson) ? con.setRequestProperty('Content-Type', 'application/json') : con.setRequestProperty('Content-Type', 'application/x-www-form-urlencoded')
        } 
        con.setDoOutput(true)

        String token = (null != autoApproverToken) ? autoApproverToken : env.CI_CRED_TOKEN
        con.setRequestProperty('PRIVATE-TOKEN', token)

        if ( null != params ) {
            StringBuffer queryParams = new StringBuffer()
            for (Map.Entry<String,Object> param : params.entrySet()) {
                if ( 0 != queryParams.length()) {
                    queryParams.append('&')
                }
                queryParams.append(URLEncoder.encode(param.getKey(), StandardCharsets.UTF_8.toString()))
                queryParams.append('=')
                queryParams.append(URLEncoder.encode(param.getValue(), StandardCharsets.UTF_8.toString()))
            }
            OutputStream output = con.getOutputStream()
            output.write(queryParams.toString().getBytes(StandardCharsets.UTF_8))

            output.flush()
        }

        if ( null != bodyJson ) {
            //System.out.println(method + ' body: ' + bodyJson)
            byte[] body = bodyJson.getBytes('utf-8')
            con.setRequestProperty('Content-Length', Integer.toString(body.length))
            con.setRequestProperty('Content-Type', 'application/json')

            OutputStream os = con.getOutputStream()
            os.write(body, 0, body.length)
        }

        int responseCode = con.getResponseCode()
        if (null != responseHeaders) {
            Map<String, List<String>> map = con.getHeaderFields()
            for (Map.Entry<String, List<String>> entry : map.entrySet()) {
                responseHeaders.put(entry.getKey(), entry.getValue())
            }
        }

        //System.out.println(method + ' response Code:  ' + responseCode)
        if ((HttpURLConnection.HTTP_OK == responseCode) ||
            (HttpURLConnection.HTTP_CREATED == responseCode) ||
            (HttpURLConnection.HTTP_ACCEPTED == responseCode) ||
            (HttpURLConnection.HTTP_NO_CONTENT == responseCode)) { //success
            BufferedReader in_ = new BufferedReader(new InputStreamReader(con.getInputStream()))
            String response = in_.lines().collect(Collectors.joining("\n"))
            //System.out.println(method + ' response: ' + response)
            return response
        }
        else {
            Output.logWarn('Failed to send ' + method + ' request ' + completeURL + '. Result is ' + responseCode)
            if ( null != params ) {
                StringBuffer sb = new StringBuffer()
                params.keySet().forEach( key -> {
                    String value = params.get(key)
                    if ( -1 != key.toLowerCase().indexOf('token') ) {
                        value = '***'
                    }
                    if ( 0 < sb.size() ) {
                        sb.append(', ')
                    }
                    sb.append(key + ': ' + value)
                })
                Output.logWarn('Params: ' + sb.toString())
            }
            if ( null != bodyJson ) {
                Output.logWarn('Body: ' + bodyJson)
            }
            if ( null != con.getErrorStream() ) {
                BufferedReader in_ = new BufferedReader(new InputStreamReader(con.getErrorStream()))
                String response = in_.lines().collect(Collectors.joining("\n"))
                Output.logWarn('Response: ' + response)
            }
            return null
        }
    }
}

