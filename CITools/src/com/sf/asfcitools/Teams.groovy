package com.sf.asfcitools

import java.util.stream.Collectors

class Teams {

    /**
     * Escapes the message in a way so it can added to a Slack block
     * @param message
     * @return
     */
    static String escapeMessage(String message) {
        if ( null != message ) {
            String escapedMessage = message.replaceAll('"', '\'')
            escapedMessage = escapedMessage.replaceAll("\\\\", "\\\\\\\\")
            return escapedMessage
        }
        else {
            return message
        }
    }

    /**
     * Returns the webhook URL used to access teams
     * @param ciConfig
     * @param channel
     * @return
     */
    static String getWebhookUrl(ciConfig, String channel) {
        String url = ciConfig['teams']['baseurl'] + '/' + channel
        return url
    }

    /**
     * Notify about PR build status
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param configBranch
     * @param repKey
     * @param state the new job state for the pull request (INPROGRESS, FAILED, SUCCESS)
     * @param message optional message to attach to the current build
     * @param error optional error object
     */
    static void notifyPRUsers(ciConfig, jobConfig, Map<String, String> env, String repKey, String configBranch, String state, String message, Object error) {
        if ( ( 'SUCCESS' == state ) || ( 'FAILED' == state ) ){
            String org = ciConfig['repkeys'][repKey]['branches'][configBranch]['sfdc']['org']
            String repository = ciConfig['repkeys'][repKey]['srcrep']

            String repositoryUrl = CI.getUIRepositoryUrl(ciConfig, repository)
            String prUrl = CI.getUIPRUrl(ciConfig, env, repository, env.PR_ID)
            String jobUrl = CI.getUIJobUrl(ciConfig, env, repository)
            String fromHashUrl = CI.getCommitUrl(ciConfig, jobConfig, env, env.FROM_HASH)
            String fromBranchUrl = CI.getUIRepositoryBranchUrl(ciConfig, repository, env.FROM_BRANCH)
            String toBranchUrl = CI.getUIRepositoryBranchUrl(ciConfig, repository, env.TO_BRANCH)
            String commitId = (null != jobConfig['COMMIT']) ? jobConfig['COMMIT']['name'] : null
            String commitUrl = (null != jobConfig['COMMIT']) ? jobConfig['COMMIT']['url'] : null

            String title = ''
            String color = '#FFFF00'//'YELLOW'
            if ( 'SUCCESS' == state ) {
                String successWarning = jobConfig['SUCCESSWARNING']
                if ( null == successWarning ) {
                    title = "Successfully executed ${env.ACTION} job for repository ${env.SRC_REP_KEY} MR ${env.PR_ID}"
                    color = '#008000'//GREEN'
                }
                else {
                    title = "Successfully executed ${env.ACTION} job for repository ${env.SRC_REP_KEY} MR ${env.PR_ID}, but with warnings."
                    color = '#A0522D'//BROWN
                }
            }
            else
            /*if ( 'FAILED' == state )*/ {
                title = "Failed executing ${env.ACTION} job for repository ${env.SRC_REP_KEY} MR ${env.PR_ID}"
                color = '#FF0000'//'RED'
            }

            String sendMessages = ''
            if (null != message) {
                sendMessages += escapeMessage(message.toString())
                sendMessages += '<br/>'
            }

            if (null != error) {
                sendMessages += escapeMessage(error.toString())
                sendMessages += '<br/>'
            }

            def escapeClosure = { text ->
                return escapeMessage(text)
            }
            def titleFormatterClosure = { title_ ->
                return "**${title_}:** "
            }
            def normalFormatterClosure = { text ->
                return text
            }
            def linkFormatterClosure = { name, url ->
                return "${name} (${url})"
            }
            def lineClosure = {prefix, title_, value ->
                return "${prefix}${title_}${(null == value) ? '' : value}"
            }
            def sequenceClosure = {previous, current ->
                return "${previous}${current}"
            }
            List<String> skippedNotificationKeys = ['PROJECT', 'REPOSITORY', 'FROM_HASH', 'FROM_BRANCH', 'TO_BRANCH', 'PR', 'JOB']
            String notifications = Notifications.generateNotificationsText(ciConfig,
                                                                           jobConfig,
                                                                           env,
                                                                           skippedNotificationKeys,
                                                                           ' ',
                                                                           '',
                                                                           '<br/>',
                                                                           escapeClosure,
                                                                           titleFormatterClosure,
                                                                           normalFormatterClosure,
                                                                           linkFormatterClosure,
                                                                           lineClosure,
                                                                           sequenceClosure)
            sendMessages += notifications

            String jsonString = """
{
  "@type": "MessageCard",
  "@context": "http://schema.org/extensions",
  "themeColor": "${color}",
  "summary": "${title}",
  "title": "${title}",
  "sections": [
    {
      "text": "${sendMessages}"
    },
  ],
  "potentialAction": [
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "Project ID: ${env.PROJECT_ID}",
      "target": [
        "${env.CI_PROJECT_URL}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "Repository: ${repository}",
      "target": [
        "${repositoryUrl}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "From hash: ${env.FROM_HASH}",
      "target": [
        "${fromHashUrl}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "From commit: ${env.FROM_BRANCH}",
      "target": [
        "${fromBranchUrl}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "To branch: ${env.TO_BRANCH}",
      "target": [
        "${toBranchUrl}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "PR Id: ${env.PR_ID}",
      "target": [
        "${prUrl}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "Job name: ${env.CI_JOB_NAME}",
      "target": [
        "${jobUrl}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "Job Id: ${env.JOB_ID}",
      "target": [
        "${jobUrl}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "Merge Commit: ${(null != commitId) ? commitId : ''}",
      "target": [
        "${(null != commitId) ? commitUrl :''}"
      ]
    }    
  ],
  "markdown": true
}
"""

            String channel = ciConfig['orgs'][org]['teams']['channel']
            if ( null == channel ) {
                channel = ciConfig['teams']['defaultchannel']
            }
            executePostRequest(ciConfig,
                               'POST',
                               env,
                               channel,
                               jsonString)
        }
    }

    /**
     * Notify about Job build status
     * @param ciConfig
     * @param jobConfig
     * @param libConfig
     * @param repKey
     * @param configBranch
     * @param state the new job state for the pull request (INPROGRESS, FAILED, SUCCESS)
     * @param message optional message to attach to the current build
     * @param error optional error object
     */
    static void notifyUsers(ciConfig, jobConfig, Map<String, String> env, String repKey, String configBranch, String state, String message, Object error) {
        if ( ( 'SUCCESS' == state ) || ( 'FAILED' == state ) ){
            String org = null
            if ( (null != env.ORG) && (!env.ORG.trim().isEmpty()) ){
                org = env.ORG
            }
            else
            if ( (null != repKey) && (null != configBranch) && (null != ciConfig['repkeys'][repKey]['branches'][configBranch]) ) {
                org = ciConfig['repkeys'][repKey]['branches'][configBranch]['sfdc']['org']
            }
            String branch = env.BRANCH
            if ( 'backup' == env.ACTION ) {
                branch = CI.getBackupBranchName(env.ORG)
            }
            else
            if ( 'warnforexpiringorgs' == env.ACTION ) {
                branch = null
            }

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

            String jobUrl = null
            String repositoryUrl = null
            if ( null != repository ) {
                jobUrl = CI.getUIJobUrl(ciConfig, env, repository)
                repositoryUrl = CI.getUIRepositoryUrl(ciConfig, repository)
            }
            String branchUrl = null
            if ( null != branch ) {
                branchUrl = CI.getUIRepositoryBranchUrl(ciConfig, repository, branch)
            }

            String title = ''
            String color = '#FFFF00'//'YELLOW'
            if ( 'SUCCESS' == state ) {
                String successWarning = jobConfig['SUCCESSWARNING']
                if ( null == successWarning ) {
                    title = "Successfully executed ${env.ACTION} job"
                    color = '#008000'//GREEN'
                }
                else {
                    title = "Successfully executed ${env.ACTION} job, but with warnings."
                    color = '#A0522D'//BROWN'
                }
            }
            else
            /*if ( 'FAILED' == state )*/ {
                title = "Failed executing ${env.ACTION} job"
                color = '#FF0000'//'RED'
            }

            String sendMessages = ''
            if (null != message) {
                sendMessages += escapeMessage(message.toString())
                sendMessages += '<br/>'
            }

            if (null != error) {
                sendMessages += escapeMessage(error.toString())
                sendMessages += '<br/>'
            }

            def escapeClosure = { text ->
                return escapeMessage(text)
            }
            def titleFormatterClosure = { title_ ->
                return "**${title_}:** "
            }
            def normalFormatterClosure = { text ->
                return text
            }
            def linkFormatterClosure = { name, url ->
                return "${name} (${url})"
            }
            def lineClosure = {prefix, title_, value ->
                return "${prefix}${title_}${(null == value) ? '' : value}"
            }
            def sequenceClosure = {previous, current ->
                return "${previous}${current}"
            }
            List<String> skippedNotificationKeys = ['PROJECT', 'REPOSITORY', 'BRANCH', 'JOB']
            String notifications = Notifications.generateNotificationsText(ciConfig,
                                                                           jobConfig,
                                                                           env,
                                                                           skippedNotificationKeys,
                                                                           ' ',
                                                                           '',
                                                                           '<br/>',
                                                                           escapeClosure,
                                                                           titleFormatterClosure,
                                                                           normalFormatterClosure,
                                                                           linkFormatterClosure,
                                                                           lineClosure,
                                                                           sequenceClosure)
            sendMessages += notifications

            String jsonString = """
{
  "@type": "MessageCard",
  "@context": "http://schema.org/extensions",
  "themeColor": "${color}",
  "summary": "${title}",
  "title": "${title}",
  "sections": [
    {
      "text": "${sendMessages}"
    }
  ],
  "potentialAction": [
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "Project ID: ${env.PROJECT_ID}",
      "target": [
        "${env.CI_PROJECT_URL}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "Repository: ${(null != repository) ? repository : ''}",
      "target": [
        "${(null != repositoryUrl) ? repositoryUrl : ''}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "Branch: ${(null != branch) ? branch : ''}",
      "target": [
        "${(null != branchUrl) ? branchUrl :''}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "Job name: ${env.CI_JOB_NAME}",
      "target": [
        "${(null != jobUrl) ? jobUrl : ''}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "Job Id: ${env.JOB_ID}",
      "target": [
        "${jobUrl}"
      ]
    },
    {
      "@context": "http://schema.org",
      "@type": "ViewAction",
      "name": "View build",
      "target": [
        "${(null != jobUrl) ? jobUrl : ''}"
      ]
    }
  ],
  "markdown": true
}
"""

            String channel = (null != org) ? ciConfig['orgs'][org]['teams']['channel'] : ciConfig['teams']['defaultchannel']
            if ( null == channel ) {
                channel = ciConfig['teams']['defaultchannel']
            }

            executePostRequest(ciConfig,
                               'POST',
                               env,
                               channel,
                               jsonString)
        }
    }

    /**
     * Notify about a scratch org pool member is assigned to a user.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param configBranch
     * @param loginURL
     * @param userName
     * @param password
     * @param contains
     */
    static void notifyPoolOrgUser(ciConfig, jobConfig, Map<String, String> env, String configBranch, String loginURL, String userName, String password, String contains) {
        //Not yet implemented as it requires a special (complex) app to send messages
        //to a user in Teams (not to a channel).
        //throw new RuntimeException('Not yet implemented')
    }

    /**
     * Notify users about an org that expires soon
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param scratchOrgs
     */
    static void warnForExpiringOrgs(ciConfig, jobConfig, Map<String, String> env, scratchOrgs) {
        String channel = ciConfig['teams']['defaultchannel']
        String color = '#FFFF00'//'YELLOW'

        String preContent = """
{
  "@type": "MessageCard",
  "@context": "http://schema.org/extensions",
  "themeColor": "${color}",
  "summary": "Action warnforexpiringorgs executed",
  "sections": ["""

        String orgsContent = ''
        scratchOrgs.each { scratchOrg ->
            if (!orgsContent.trim().isEmpty()) {
                orgsContent += ','
            }
            orgsContent += """
    {
      "activityTitle": "${scratchOrg.OrgName}",
      "facts": [
        {
          "name": "Login Url",
          "value": "${scratchOrg.LoginUrl}"
        },
        {
          "name": "User email",
          "value": "${scratchOrg.SignupEmail}"
        },
        {
          "name": "User name",
          "value": "${scratchOrg.SignupUsername}"
        },
        {
          "name": "Expiration date",
          "value": "${scratchOrg.ExpirationDate}"
        }
      ]
    }"""
        }

        String postContent = """
  ]
}
"""
        executePostRequest(ciConfig,
                   'POST',
                           env,
                           channel,
                           preContent + orgsContent + postContent)
    }

    /**
     * Executes a Post and Put rest request
     * @param ciConfig
     * @param method
     * @param env
     * @param channel
     * @param bodyJson
     * @return response
     */
    static String executePostRequest(ciConfig, String method, Map<String, String> env, String channel, String bodyJson) {
        String completeURL = getWebhookUrl(ciConfig, channel)

        System.out.println('Teams request with method ' + method + ' to url ' + completeURL)

        HttpURLConnection con = (HttpURLConnection) new URL(completeURL).openConnection()
        con.setRequestMethod(method)
        con.setDoOutput(true)

        if ( null != bodyJson ) {
            //System.out.println(method + ' body: ' + bodyJson)
            byte[] body = bodyJson.getBytes('utf-8')
            con.setRequestProperty('Content-Length', Integer.toString(body.length))
            con.setRequestProperty('Content-Type', 'application/json')

            OutputStream os = con.getOutputStream()
            os.write(body, 0, body.length)
        }

        int responseCode = con.getResponseCode()

        //System.out.println(method + ' response Code:  ' + responseCode)
        //System.out.println(method + ' response Message: ' + con.getResponseMessage())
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
            Output.logWarn('Failed to send post request ' + completeURL + '. Result is ' + responseCode)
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
