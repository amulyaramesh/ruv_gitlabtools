package com.sf.asfcitools

import groovy.json.JsonSlurper

import java.util.stream.Collectors

/**
 * Slack support.
 * This requires a Slack App created and configured in Slack. The app must also be assigned to the channel which should
 * get the messages.
 */
class Slack {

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
     * Returns the webhook URL used to access Slack
     * @param ciConfig
     * @param service
     * @return
     */
    static String getBaseUrl(ciConfig, String service) {
        String url = ciConfig['slack']['baseurl'] + '/' + service
        return url
    }

    /**
     * Notify about PR build status
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repKey
     * @param configBranch
     * @param state the new job state for the pull request (INPROGRESS, FAILED, SUCCESS)
     * @param message optional message to attach to the current build
     * @param error optional error object
     */
    static void notifyPRUsers(ciConfig, jobConfig, Map<String, String> env, String repKey, String configBranch, String state, String message, Object error) {
        if ( ( 'SUCCESS' == state ) || ( 'FAILED' == state ) ){
            String org = ciConfig['repkeys'][repKey]['branches'][configBranch]['sfdc']['org']
            String repository = ciConfig['repkeys'][repKey]['srcrep']
            String repositoryUrl = CI.getUIRepositoryUrl(ciConfig, repository)
            String fromHashUrl = CI.getCommitUrl(ciConfig, jobConfig, env, env.FROM_HASH)
            String fromBranchUrl = CI.getUIRepositoryBranchUrl(ciConfig, repository, env.FROM_BRANCH)
            String toBranchUrl = CI.getUIRepositoryBranchUrl(ciConfig, repository, env.TO_BRANCH)
            String prUrl = CI.getUIPRUrl(ciConfig, env, repository, env.PR_ID)
            String jobUrl = CI.getUIJobUrl(ciConfig, env, repository)
            String commitId = (null != jobConfig['COMMIT']) ? jobConfig['COMMIT']['name'] : null
            String commitUrl = (null != jobConfig['COMMIT']) ? jobConfig['COMMIT']['url'] : null

            String title = ''
            if ( 'SUCCESS' == state ) {
                String successWarning = jobConfig['SUCCESSWARNING']
                if ( null == successWarning ) {
                    title = "Successfully executed ${env.ACTION} job for repository ${env.SRC_REP_KEY} MR ${env.PR_ID}"
                }
                else {
                    title = "Successfully executed ${env.ACTION} job for repository ${env.SRC_REP_KEY} MR ${env.PR_ID}, but with warnings."
                }
            }
            else
            /*if ( 'FAILED' == state )*/ {
                title = "Failed executing ${env.ACTION} job for repository ${env.SRC_REP_KEY} MR ${env.PR_ID}"
            }

            String sendMessages = ''
            if (null != message) {
                if (0 < sendMessages.length()) {
                    sendMessages += '\\n'
                }
                sendMessages += escapeMessage(message.toString())
                sendMessages += '\\n'
            }

            if (null != error) {
                if (0 < sendMessages.length()) {
                    sendMessages += '\\n'
                }
                sendMessages += escapeMessage(error.toString())
                sendMessages += '\\n'
            }

            def escapeClosure = { text ->
                return escapeMessage(text)
            }
            def titleFormatterClosure = { title_ ->
                return "*${title_}:* "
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
                                                                           '\\n',
                                                                           escapeClosure,
                                                                           titleFormatterClosure,
                                                                           normalFormatterClosure,
                                                                           linkFormatterClosure,
                                                                           lineClosure,
                                                                           sequenceClosure)
            sendMessages += notifications

            String channel = ciConfig['orgs'][org]['slack']['channel']
            if ( null == channel ) {
                channel = ciConfig['slack']['defaultchannel']
            }
            String tokenId = ciConfig['orgs'][org]['slack']['accesstokencredid']
            if ( null == tokenId ) {
                tokenId = ciConfig['slack']['defaultaccesstokencredid']
            }

            String jsonString = """
{
  "channel": "${channel}",
  "blocks": [
    {
      "type": "section",
      "text": {
        "text": "*${title}*",
        "type": "mrkdwn"
      }
    },
    {
      "type": "section",
      "text": {
        "text": "${sendMessages}",
        "type": "mrkdwn"
      }
    },
    {
      "type": "divider"
    },
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "Project ID"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${env.PROJECT_ID}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${env.CI_PROJECT_URL}",
        "action_id": "button-action"
      }
    },
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "Repository"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${repository}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${repositoryUrl}",
        "action_id": "button-action"
      }
    },
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "From commit"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${env.FROM_HASH}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${fromHashUrl}",
        "action_id": "button-action"
      }
    },
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "From branch"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${env.FROM_BRANCH}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${fromBranchUrl}",
        "action_id": "button-action"
      }
    },
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "To branch"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${env.TO_BRANCH}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${toBranchUrl}",
        "action_id": "button-action"
      }
    },
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "PR Id"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${env.PR_ID}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${prUrl}",
        "action_id": "button-action"
      }
    },
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "Job name"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${env.CI_JOB_NAME}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${jobUrl}",
        "action_id": "button-action"
      }
    },
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "Job Id"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${env.JOB_ID}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${jobUrl}",
        "action_id": "button-action"
      }
    }
"""
            if ( null != commitId) {
                jsonString += """,
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "Merge commit"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${commitId}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${commitUrl}",
        "action_id": "button-action"
      }
    }
"""            }

            jsonString += """
  ]
}
"""

            executeRequest(ciConfig,
                              'POST',
                               env,
                              'chat.postMessage',
                               tokenId,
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
            if ( (null != env.ORG) && (!env.ORG.trim().isEmpty()) ) {
                org = env.ORG
            }
            else
            if ( (null != repKey) && (null != configBranch) && (null != ciConfig['repkeys'][repKey]['branches'][configBranch]) ) {
                org = ciConfig['repkeys'][repKey]['branches'][configBranch]['sfdc']['org']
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

            String branch = env.BRANCH
            if ( 'backup' == env.ACTION ) {
                branch = CI.getBackupBranchName(env.ORG)
            }
            else
            if ( 'warnforexpiringorgs' == env.ACTION ) {
                branch = null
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
            if ( 'SUCCESS' == state ) {
                String successWarning = jobConfig['SUCCESSWARNING']
                if ( null == successWarning ) {
                    title = "Successfully executed ${env.ACTION} job"
                }
                else {
                    title = "Successfully executed ${env.ACTION} job, but with warnings."
                }
            }
            else
            /*if ( 'FAILED' == state )*/ {
                title = "Failed executing ${env.ACTION} job"
            }

            String sendMessages = ''
            if (null != message) {
                if (0 < sendMessages.length()) {
                    sendMessages += '\n'
                }
                sendMessages += escapeMessage(message.toString())
                sendMessages += '\n'
            }

            if (null != error) {
                if (0 < sendMessages.length()) {
                    sendMessages += '\n'
                }
                sendMessages += escapeMessage(error.toString())
                sendMessages += '\n\n'
            }

            def escapeClosure = { text ->
                return escapeMessage(text)
            }
            def titleFormatterClosure = { title_ ->
                return "*${title_}:* "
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
                                                                            '\n',
                                                                            escapeClosure,
                                                                            titleFormatterClosure,
                                                                            normalFormatterClosure,
                                                                            linkFormatterClosure,
                                                                            lineClosure,
                                                                            sequenceClosure)
            sendMessages += notifications

            String channel = (null != org) ? ciConfig['orgs'][org]['slack']['channel'] : ciConfig['slack']['defaultchannel']
            if ( null == channel ) {
                channel = ciConfig['slack']['defaultchannel']
            }
            String tokenId = (null != org) ? ciConfig['orgs'][org]['slack']['accesstokencredid'] : ciConfig['slack']['defaultaccesstokencredid']
            if ( null == tokenId ) {
                tokenId = ciConfig['slack']['defaultaccesstokencredid']
            }

            String jsonString = """
{
  "channel": "${channel}",
  "blocks": [
    {
      "type": "section",
      "text": {
        "text": "*${title}*",
        "type": "mrkdwn"
      }
    },
    {
      "type": "section",
      "text": {
        "text": "${sendMessages}",
        "type": "mrkdwn"
      }
    },
    {
      "type": "divider"
    },
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "Project ID"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${env.PROJECT_ID}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${env.CI_PROJECT_URL}",
        "action_id": "button-action"
      }
    }"""
            if ( null != repository) {
                jsonString += """,
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "Repository"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${repository}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${repositoryUrl}",
        "action_id": "button-action"
      }
    }"""
            }
            if ( null != branch) {
                jsonString += """,
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "Branch"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${branch}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${branchUrl}",
        "action_id": "button-action"
      }
    }"""
            }
            if ( null != jobUrl) {
                jsonString += """,
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "Job name"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${env.CI_JOB_NAME}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${jobUrl}",
        "action_id": "button-action"
      }
    }"""
            }
            if ( null != jobUrl) {
                jsonString += """,
    {
      "type": "section",
      "text": {
        "type": "mrkdwn",
        "text": "Job Id"
      },
      "accessory": {
        "type": "button",
        "text": {
          "type": "plain_text",
          "text": "${env.JOB_ID}",
          "emoji": true
        },
        "value": "click_me_123",
        "url": "${jobUrl}",
        "action_id": "button-action"
      }
    }"""
    }
                jsonString += """
  ]
}
"""

            executeRequest(ciConfig,
                           'POST',
                           env,
                           'chat.postMessage',
                           tokenId,
                           jsonString)
        }
    }

    /**
     * Notify about a scratch org pool member is assigned to a user.
     * Attention: This requires that an email address is used for USEDBY,
     * but this is never validated.
     * But how to do that as Salesforce user names are looking like email addresses?
     * Also, the message is shown only in Apps/<App Name>, not under Direct messages/<User name>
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
        String org = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['sfdc']['org']
        String tokenId = ciConfig['orgs'][org]['slack']['accesstokencredid']

        //Find the ID of the user by searching for the email address
        String emailAddress = env.USEDBY
        String address = emailAddress.replaceAll(/'/, "\\'").replaceAll(/"/, '\"')

        String response = executeRequest(ciConfig,
                                            'GET',
                                            env,
                                            'users.lookupByEmail?email=' + address,
                                            tokenId,
                                           null)
        String userId = null
        if ( null != response ) {
            JsonSlurper slurper = new JsonSlurper()
            Object rObj = slurper.parseText(response.toString())
            userId = rObj.user.id
            System.out.println('ID of Slack user with email address ' + env.USEDBY + ' is: ' + userId)
        }

        String channel = null
        String content = """
{
  "users": "${userId}"
}
"""
        //Open a conversation
        response = executeRequest(ciConfig,
                                  'POST',
                                  env,
                                  'conversations.open',
                                  tokenId,
                                  content)
        if (null != response) {
            JsonSlurper slurper = new JsonSlurper()
            Object rObj = slurper.parseText(response.toString())
            channel = rObj.channel.id
            System.out.println('ID of channel for conversation with Slack user with email address ' + env.USEDBY + ' is: ' + channel)
        }
        else {
            System.out.println('Could not open Slack channel for user with email address ' + env.USEDBY)
            return
        }

        //Send message to private channel
        String orgDefinitionFile = env.ORGDEFINITIONFILE.replaceAll("\\\\", '/')
        String userDefinitionFile = (null == env.USERDEFINITIONFILE || env.USERDEFINITIONFILE.trim().isEmpty()) ? '-' : env.USERDEFINITIONFILE.replaceAll("\\\\", '/')
        String postfix = (null == env.POSTFIX || env.POSTFIX.trim().isEmpty()) ? '-' : env.POSTFIX
        content = """
{
  "channel": "${channel}",
  "blocks": [
    {
      "type": "section",
      "text": {
        "text": "<@${userId}>: Successfully checked out scratch org from pool.",
        "type": "mrkdwn"
      }
    },
    {
      "type": "divider"
    },
    {
      "type": "section",
      "text": {
        "text": "Pool information:",
        "type": "mrkdwn"
      },
      "fields": [
        {
          "type": "plain_text",
          "text": "SRC_REP_KEY"
        },
        {
          "type": "plain_text",
          "text": "${env.SRC_REP_KEY}"
        },
        {
          "type": "plain_text",
          "text": "BRANCH"
        },
        {
          "type": "plain_text",
          "text": "${env.BRANCH}"
        },
        {
          "type": "plain_text",
          "text": "ORGDEFINITIONFILE"
        },
        {
          "type": "plain_text",
          "text": "${orgDefinitionFile}"
        },
        {
          "type": "plain_text",
              "text": "USERDEFINITIONFILE"
        },
        {
          "type": "plain_text",
          "text": "${userDefinitionFile}"
        },
        {
          "type": "plain_text",
          "text": "POSTFIX"
        },
        {
          "type": "plain_text",
          "text": "${postfix}"
        }
      ]
    },
    {
      "type": "divider"
    },
    {
      "type": "section",
      "text": {
        "text": "Org information:",
        "type": "mrkdwn"
      },
      "fields": [
        {
          "type": "plain_text",
          "text": "Login URL"
        },
        {
          "type": "plain_text",
          "text": "${loginURL}"
        },
        {
          "type": "plain_text",
          "text": "User name"
        },
        {
          "type": "plain_text",
          "text": "${userName}"
        },
        {
          "type": "plain_text",
          "text": "Password"
        },
        {
          "type": "plain_text",
          "text": "${password}"
        },
        {
          "type": "plain_text",
          "text": "Contains"
        },
        {
          "type": "plain_text",
          "text": "${contains}"
        }
      ]
    },
    {
      "type": "divider"
    },
    {
      "type": "section",
      "text": {
        "text": "Please change the password immediately.",
        "type": "mrkdwn"
      }
    },
  ]
}
"""
        response = executeRequest(ciConfig,
                                  'POST',
                                  env,
                                  'chat.postMessage',
                                  tokenId,
                                  content)
        if ( null != response ) {
            System.out.println('Message has been sent to conversation with Slack user with email address ' + env.USEDBY + ': ' + response)
        }
    }

    /**
     * Notify users about an org that expires soon
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param scratchOrgs
     */
    static void warnForExpiringOrgs(ciConfig, jobConfig, Map<String, String> env, scratchOrgs) {
        String channel = ciConfig['slack']['defaultchannel']
        String tokenId = ciConfig['slack']['defaultaccesstokencredid']

        String preContent = """
{
  "channel": "${channel}",
  "blocks": [
    {
      "type": "section",
      "text": {
        "text": "The following org will expire soon:",
        "type": "mrkdwn"
      }
    },
    {
      "type": "divider"
    }"""

        String orgsContent = ''
        scratchOrgs.each { scratchOrg ->
            if (!orgsContent.trim().isEmpty()) {
                orgsContent += ','
                orgsContent += """
    {
      "type": "divider"
    },"""
            }

            orgsContent += """
    {
      "type": "section",
      "text": {
        "text": "${scratchOrg.OrgName}",
        "type": "mrkdwn"
      },
      "fields": [
        {
          "type": "plain_text",
          "text": "Login Url"
        },
        {
          "type": "plain_text",
          "text": "${scratchOrg.LoginUrl}"
        },
        {
          "type": "plain_text",
          "text": "User email"
        },
        {
          "type": "plain_text",
          "text": "${scratchOrg.SignupEmail}"
        },
        {
          "type": "plain_text",
          "text": "User name"
        },
        {
          "type": "plain_text",
          "text": "${scratchOrg.SignupUsername}"
        },
        {
          "type": "plain_text",
          "text": "Expiration date"
        },
        {
          "type": "plain_text",
          "text": "${scratchOrg.ExpirationDate}"
        }
      ]
    }"""
        }

        String postContent = """
  ]
}
"""
        executeRequest(ciConfig,
                           'POST',
                           env,
                           'chat.postMessage',
                           tokenId,
                           preContent + orgsContent + postContent)
    }


    /**
     * Executes a Post and Put rest request
     * @param ciConfig
     * @param method
     * @param env
     * @param service
     * @param tokenId
     * @param bodyJson
     * @return response
     */
    static String executeRequest(ciConfig, String method, Map<String, String> env, String service, String tokenId, String bodyJson) {
        String completeURL = getBaseUrl(ciConfig, service)
        String token = env.get(tokenId)

        System.out.println('Slack request with method ' + method + ' to url ' + completeURL)

        HttpURLConnection con = (HttpURLConnection) new URL(completeURL).openConnection()
        con.setRequestMethod(method)
        con.setDoOutput(true)
        con.setRequestProperty('Authorization', 'Bearer ' + token)

        if ( null != bodyJson ) {
            //System.out.println(method + ' body: ' + bodyJson)
            byte[] body = bodyJson.getBytes('utf-8')
            con.setRequestProperty('Content-Length', Integer.toString(body.length))
            con.setRequestProperty('Content-Type', 'application/json; charset=utf-8')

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

            JsonSlurper slurper = new JsonSlurper()
            Object rObj = slurper.parseText(response.toString())
            if ( true != rObj.ok) {
                Output.logWarn('Failed to send ' + method + ' request ' + completeURL + ': ' + response)
                if ( null != bodyJson ) {
                    Output.logWarn('Body: ' + bodyJson)
                }
                return null
            }

            return response
        }
        else {
            Output.logWarn('Failed to send ' + method + ' request ' + completeURL + '. Result is ' + responseCode)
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
