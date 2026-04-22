package com.sf.asfcitools

import groovy.json.JsonSlurper

import java.nio.charset.StandardCharsets
import java.util.regex.Matcher
import java.util.regex.Pattern
import java.util.stream.Collectors

class ServiceNow {

    static private String accessToken = null

    /**
     * Add a comment to an issue.
     * https://timdietrich.me/blog/servicenow-table-api-comments-work-notes/
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param issueName
     * @param comment
     */
    static void addCommentToIssue(ciConfig, jobConfig, Map<String, String> env, String issueName, String comment) {
        boolean serviceNowAvailable = (null != ciConfig['servicenow']) ? true : false
        if ( serviceNowAvailable ) {
            String issueId = ServiceNow.getIssueIdForIssueName(ciConfig, jobConfig, env, issueName)

            Map<String, String> params = new LinkedHashMap<>()
            params.put('comments', comment) //comment that customers can see
            //params.put('work_notes', comment) //for an internal-only

            String method = 'PATCH'
            String apiUrl = "api/now/table/incident/${issueId}?sysparm_limit=10"
            String response = ServiceNow.executeRequest(ciConfig, jobConfig, env, method, apiUrl, null, params)
            if (null == response) {
                Output.logError("Could not add comment ${comment} to issue ${issueName}. Ignoring this error.")
            }
        }
    }

    /**
     * Checks whether all issues referenced in a branch name are approved.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param configBranch
     * @param branchName
     * @return true if all are approved
     */
    static boolean checkApprovalStatusOfIssues(ciConfig, jobConfig, Map<String, String> env, String configBranch, String branchName) {
        boolean serviceNowAvailable = (null != ciConfig['servicenow']) ? true : false
        String checkApprovalStatusIssuePattern = null
        if ( (true == serviceNowAvailable) &&
             (null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['servicenow']) &&
             (null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['servicenow']['checkapprovalstatusofissues']) ) {
            checkApprovalStatusIssuePattern = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['servicenow']['checkapprovalstatusofissues']
        }

        boolean allApproved = true
        if ( null != checkApprovalStatusIssuePattern ) {
            List<String> issueNames = ServiceNow.getIssuesNameFromBranchName(ciConfig, jobConfig, env, branchName, checkApprovalStatusIssuePattern)
            if ( null != issueNames ) {
                issueNames.forEach(issueName -> {
                    if ( ! ServiceNow.isIssueApproved(ciConfig, jobConfig, env, configBranch, issueName) ) {
                        System.out.println("Issue ${issueName} is not approved.")
                        allApproved = false
                    }
                })
            }
        }
        return allApproved
    }

    /**
     * Executes a rest request against ServiceNow
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param method
     * @param url starts after the base url
     * @param bodyJson
     * @param params
     * @return response
     */
    static String executeRequest(ciConfig, jobConfig, env, String org, String method, String url, String bodyJson, Map<String, String> params = null) {
        String baseUrl = ciConfig['servicenow']['baseurl']
        String completeURL = "${baseUrl}/${url}"

        System.out.println('Execute request to ' + org + ' with method ' + method + ' to url ' + completeURL)

        HttpURLConnection con = (HttpURLConnection) new URL(completeURL).openConnection()
        con.setDoOutput(true)

        //Set the authorization for all requests except when getting the access token
        if ( ! url.contains("/oauth_token.do") ) {
            con.setRequestProperty('Accept', 'application/json')
            con.setRequestProperty('Authorization', 'Bearer ' + ServiceNow.accessToken)
        }

        if ( null != bodyJson ) {
            //System.out.println(method + ' body: ' + bodyJson)
            byte[] body = bodyJson.getBytes('utf-8')
            con.setRequestProperty('Content-Length', Integer.toString(body.length))
            con.setRequestProperty('Content-Type', 'application/json; charset=utf-8')

            OutputStream os = con.getOutputStream()
            os.write(body, 0, body.length)
        }

        if ( null != params ) {
System.out.println(method + ' params: ' +  + params.toString())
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
        int responseCode = con.getResponseCode()

System.out.println(method + ' response Code:  ' + responseCode)
System.out.println(method + ' response Message: ' + con.getResponseMessage())
        if ( (HttpURLConnection.HTTP_OK == responseCode) ||
             (HttpURLConnection.HTTP_CREATED == responseCode) ||
             (HttpURLConnection.HTTP_ACCEPTED == responseCode) ||
             (HttpURLConnection.HTTP_NO_CONTENT == responseCode)) { //success
            BufferedReader in_ = new BufferedReader(new InputStreamReader(con.getInputStream()))
            String response = in_.lines().collect(Collectors.joining("\n"))
System.out.println(method + ' response: ' + response)
            return response
        }
        else {
            String message = 'Failed to send request to ' + org + ' with method ' + method + ' to url ' + completeURL + '.'
            if ( null != bodyJson ) {
                message += ' Body was: \'' + bodyJson + '\'.'
            }
            message += ' Result is ' + responseCode + '.'
            if ( null != con.getErrorStream() ) {
                BufferedReader in_ = new BufferedReader(new InputStreamReader(con.getErrorStream()))
                String response = in_.lines().collect(Collectors.joining("\n"))
                message += ' Response is \'' + response + '\'.'
            }
            throw new RuntimeException(message)
        }
    }

    /**
     * Get issue names from branch name
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param branch name
     * @return issue names of null if nothing found
     */
    static List<String> getIssuesNameFromBranchName(ciConfig, jobConfig, Map<String, String> env, String branchName) {
        if ( (null != ciConfig['servicenow']) &&
             (null != ciConfig['servicenow']['issuepattern']) ) {
            String pattern = ciConfig['servicenow']['issuepattern']
            return getIssuesNameFromBranchName(ciConfig, jobConfig, env, branchName, pattern)
        }
        return null
    }

    /**
     * Get issue names from branch name
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param branch name
     * @param pattern
     * @return issue names of null if nothing found
     */
    static List<String> getIssuesNameFromBranchName(ciConfig, jobConfig, Map<String, String> env, String branchName, String pattern) {
        List<String> issues = null
        if ( null != pattern ) {
            Pattern finalPattern = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE)
            Matcher matcher = branchName =~ finalPattern
            while (matcher.find()) {
                String issue = matcher.group(1) + matcher.group(2)
                issue = issue.toUpperCase()
                if ( null == issues ) {
                    issues = new ArrayList<>()
                }
                issues.add(issue)
            }
        }
        return issues
    }

    /**
     * Gets the sys_id for an issue name
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param issueName
     * @return issue Id (sys_id)
     */
    static boolean getIssueIdForIssueName(ciConfig, jobConfig, Map<String, String> env, String issueName) {
        String tableName = ServiceNow.getTableNameForIssueName(ciConfig, jobConfig, env, issueName)

        //https://***.service-now.com/now/api/now/table/<table name>?number=<issue Name>
        String issueId = null
        String method = 'GET'
        String apiUrl = "api/now/table/${tableName}?number=${issueName}"
        String response = ServiceNow.executeRequest(ciConfig, jobConfig, env, method, apiUrl)
        if (null != response) {
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            def results = responseJson['results']
            if ( null != results ) {
                def issueDetails = results[0]
                issueId = issueDetails['sys_id']
            }
        }
        if ( null == issueId ) {
            throw new RuntimeException("Error: Could not find the sys_id of issue with name ${issueName} looked up in table with name ${tableName}")
        }

        return issueId
    }

    /**
     * Gets an issue with a specific Id
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param tableName
     * @param issueId
     * @return
     */
    static Object getIssueWithId(ciConfig, jobConfig, Map<String, String> env, String tableName, String issueId) {
        String method = 'GET'
        //String apiUrl = "api/now/table/${tableName}/${issueId}?sysparm_display_value=all"
        String apiUrl = "api/now/table/${tableName}/${issueId}"
        String response = ServiceNow.executeRequest(ciConfig, jobConfig, env, method, apiUrl, null)
        if (null != response) {
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            Object result = responseJson['result']
            return result
        }
        return null
   }
    /**
     * Gets the table name for an issue
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param issueName
     * @return table name
     */
    static String getTableNameForIssueName(ciConfig, jobConfig, Map<String, String> env, String issueName) {
        //Table name depends on the issue name.
        //Find the table that belongs to the issue
        Map<String, String> tableMapping = ciConfig['servicenow']['tablemappings']

        String pattern = ciConfig['servicenow']['issuepattern']
        Pattern finalPattern = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE)
        Matcher matcher = issueName =~ finalPattern
        String tableShortcut = null
        while (matcher.find()) {
            tableShortcut = matcher.group(1)
        }

        String tableName = null
        if ( null != tableShortcut ) {
            tableName = tableMapping[tableShortcut]
        }
        if ( null == tableName ) {
            throw new RuntimeException("Error: Could not detect ServiceNow table name for issue ${issueName}")
        }

        return tableName
    }

    /**
     * Handle a branch pushed event
     * @param ciConfig
     * @param jobConfig
     * @param env
     */
    static void handleBranchPushedEvent(ciConfig, jobConfig, Map<String, String> env) {
        boolean serviceNowAvailable = (null != ciConfig['servicenow']) ? true : false
        if ( serviceNowAvailable ) {
            List<String> issueNames = ServiceNow.getIssuesNameFromBranchName(ciConfig, jobConfig, env, env.BRANCH)
            if ( null != issueNames ) {
                String comment = "Feature branch ${env.BRANCH} has been created for this issue."
                issueNames.forEach(issueName -> {
                    //Attach the branch
                    System.out.println("Add related branch ${env.BRANCH} as comment in the issue ${issueName}")
                    ServiceNow.addCommentToIssue(ciConfig, jobConfig, env, issueName, comment)
                })
            }
            else {
                System.out.println("Branch ${env.BRANCH} seems to belong to no ServiceNow issue.")
            }
        }
    }

    /**
     * Handles results of pr or job executions.
     * This notifies the ALM application about the execution of the job itself,
     * but also does other activities like marking artifacts to be kept.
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
    static void handleExecutionResults(ciConfig, jobConfig, Map<String, String> env, String repKey, String configBranch, String action, String state, Object message, Object error) {
        ServiceNow.notifyAboutJobExecution(ciConfig, jobConfig, env, repKey, configBranch, env.ACTION, state, message, error)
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
        ServiceNow.handleExecutionResults(ciConfig, jobConfig, env, repKey, configBranch, action, state, message, error)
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
        ServiceNow.handleExecutionResults(ciConfig, jobConfig, env, repKey, configBranch, action, state, message, error)
    }

    /**
     * Checks whether an issues is approved.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param configBranch
     * @param issueName
     * @return true if approved
     */
    static boolean isIssueApproved(ciConfig, jobConfig, Map<String, String> env, String configBranch, String issueName) {
        boolean serviceNowAvailable = (null != ciConfig['servicenow']) ? true : false
        if ( serviceNowAvailable ) {
            String tableName = ServiceNow.getTableNameForIssueName(ciConfig, jobConfig, env, issueName)
            String issueId = ServiceNow.getIssueIdForIssueName(ciConfig, jobConfig, env, issueName)
            Object issue = ServiceNow.getIssueWithId(ciConfig, jobConfig, env, tableName, issueId)

            List<Number> approvedStatuses = ciConfig['servicenow']['approvedstatuses'][tableName]
            if ( null == approvedStatuses ) {
                throw new RuntimeException("Error: Could not find the ServiceNow resolved statuses for table with name ${tableName} in ciconfig.json")
            }

            String statusNumber = issue['incident_state']
            if ( (null != statusNumber) && approvedStatuses.contains(statusNumber) ) {
                return true
            }
        }
        return false
    }

    /**
     * Login and create an authentication token.
     * See https://www.servicenow.com/docs/de-DE/bundle/yokohama-api-reference/page/integrate/inbound-rest/reference/r_RESTOAuthExample.html
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param path
     * @param org
     * @return authentication token
     */
    static String login(ciConfig, jobConfig, Map<String, String> env) {
        if ( null == ServiceNow.accessToken ) {
            String userName = env.get(ciConfig['servicenow']['username'])
            String password = env.get(ciConfig['servicenow']['password'])
            String clientId = env.get(ciConfig['servicenow']['SERVICENOW_CLIENTID'])
            String clientSecret = env.get(ciConfig['servicenow']['SERVICENOW_CLIENTSECRET'])

            Map<String, String> params = new LinkedHashMap<>()
            params.put('grant_type', 'password')
            params.put('username', userName)
            params.put('password', password)
            params.put('client_id', clientId)
            params.put('client_secret', clientSecret)

            String method = 'POST'
            String apiUrl = "/oauth_token.do"
            String response = ServiceNow.executeRequest(ciConfig, jobConfig, env, method, apiUrl, null, params)
            if (null != response) {
                JsonSlurper slurper = new JsonSlurper()
                Object responseJson = slurper.parseText(response.toString())
                def access_token = responseJson['access_token']
                ServiceNow.accessToken = access_token
            }
        }

        return ServiceNow.accessToken
    }

    /**
     * Notifies about job execution
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repKey
     * @param configBranch
     * @param action
     * @param state the new job state for the pull request (INPROGRESS, FAILED, SUCCESS)
     * @param message optional message or array of messages to attach to the current build
     * @param error optional error object
     * @return the job execution record Id
     */
    static String notifyAboutJobExecution(ciConfig, jobConfig, Map<String, String> env, String repKey, String configBranch, String action, String state, Object message, Object error) {

        boolean serviceNowAvailable = (null != ciConfig['servicenow']) ? true : false

        if ( serviceNowAvailable && (null != env.PR_ID) ) {
            String status = null
            if ('SUCCESS' == state) {
                String successWarning = jobConfig['SUCCESSWARNING']
                if (null == successWarning) {
                    status = 'Completed'
                }
                else {
                    status = 'Completed with error or warning'
                }
            }
            else
            if ('FAILED' == state) {
                status = 'Failed'
            }
            else {
                status = 'Started'
            }

            String checkOnly = null
            if ((null != env.CHECKONLY) && (!env.CHECKONLY.trim().isEmpty()) && ('true' == env.CHECKONLY.toLowerCase())) {
                checkOnly = 'check-only '
            }
            else
            if ('analyze_pr' == env.ACTION) {
                checkOnly = 'check-only '
            }
            else
            if ('deploy_pr' == env.ACTION) {
                checkOnly = ''
            }

            String comment = "The ${checkOnly}job with Id ${env.JOB_ID} ended with status ${status}."

            comment += " The PR ${env.PR_ID} contains more information."

            List<String> issueNames = ServiceNow.getIssuesNameFromBranchName(ciConfig, jobConfig, env, env.FROM_BRANCH)
            if ( null != issueNames ) {
                issueNames.forEach(issueName -> {
                    //Attach the branch
                    System.out.println("Add job execution comment in the issue ${issueName}")
                    ServiceNow.addCommentToIssue(ciConfig, jobConfig, env, issueName, comment)
                })
            }
            else {
                System.out.println("Branch ${env.FROM_BRANCH} seems to belong to no ServiceNow issue.")
            }
        }
        return null
    }

    /**
     * Updates issues mentioned in the PR source branch
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param jobId
     * @param prId
     * @param prInfos
     * @return the job execution record Id
     */
    static void updateIssues(ciConfig, jobConfig, Map<String, String> env, String jobId, String prId, Map<String, String> prInfos) {
        boolean serviceNowAvailable = (null != ciConfig['servicenow']) ? true : false
        String mergeCommit = prInfos.get('mergeCommit')

        //Update the issue with the merge commit Id
        if ( serviceNowAvailable && (null != mergeCommit) ) {
            String branch = prInfos.get('sourceBranch')

            String repository = ciConfig['repkeys'][env.SRC_REP_KEY]['srcrep']
            //String branchUrl = CI.getUIRepositoryBranchUrl(ciConfig, repository, branch)

            //String prUrl = CI.getUIPRUrl(ciConfig, env, repository, prId)
            //String commitUrl = CI.getCommitUrl(ciConfig, jobConfig, env, mergeCommit)

            String mergeCommitText = "Merge commit ${mergeCommit} into branch ${branch} (PR ${prId})"
            List<String> issueNames = ServiceNow.getIssuesNameFromBranchName(ciConfig, jobConfig, env, branch)
            if ( null != issueNames ) {
                System.out.println("Update merge commit ${mergeCommit} in the first of the issues ${issueNames}")

                issueNames.forEach(issueName -> {
                    //Attach the commit id
                    System.out.println("Add merge commit ${mergeCommit} as comment in the issue ${issueName}")
                    ServiceNow.addCommentToIssue(ciConfig, jobConfig, env, issueName, mergeCommitText)
                })
            }
            else {
                System.out.println("No issue found to update.")
            }
        }
    }
}