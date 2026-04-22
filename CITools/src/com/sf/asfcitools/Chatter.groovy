package com.sf.asfcitools

/**
 * See also https://developer.salesforce.com/docs/atlas.en-us.chatterapi.meta/chatterapi/connect_resources_feed_element.htm
 * example named "Example for posting a rich-text feed item using the request body"
 *
 * https://developer.salesforce.com/docs/atlas.en-us.chatterapi.meta/chatterapi/connect_requests_feed_item_input.htm
 * https://developer.salesforce.com/docs/atlas.en-us.chatterapi.meta/chatterapi/connect_responses_feed_item_body.htm
 *
 * See https://trailhead.salesforce.com/trailblazer-community/feed/0D54V00007T47FQSAZ for line feed problems.
 */
class Chatter {

    /**
     * Escapes the message in a way so it can added to a json
     * @param message
     * @return
     */
    static String escapeMessage(String message) {
        if ( null != message ) {
            String escapedMessage = message.replaceAll('\n', '\\\\n')
            escapedMessage = escapedMessage.replaceAll('"', '\'')
            escapedMessage = escapedMessage.replaceAll("\\\\", "\\\\\\\\")
            return escapedMessage
        }
        else {
            return message
        }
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
            if ( ! loginIntoOrg(ciConfig, jobConfig, env) ) {
                return
            }

            String org = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['sfdc']['org']
            String parentId = null
            if ( null != ciConfig['orgs'][org]['chatter'] ) {
                parentId = ciConfig['orgs'][org]['chatter']['parentid']
            }
            if ( null == parentId ) {
                parentId = ciConfig['chatter']['defaultparentId']
            }

            String segments = ''
            if ( 'SUCCESS' == state ) {
                String successWarning = jobConfig['SUCCESSWARNING']
                if ( null == successWarning ) {
                    segments = paragraph(sequence(bold('Successfully'), normal(' executed '), bold(env.ACTION), normal(" job for repository ${env.SRC_REP_KEY} MR ${env.PR_ID}")))
                }
                else {
                    segments = paragraph(sequence(bold('Successfully'), normal(' executed '), bold(env.ACTION), normal(" job for repository ${env.SRC_REP_KEY} MR ${env.PR_ID}, but with warnings.")))
                }
            }
            else
            /*if ( 'FAILED' == state )*/ {
                segments = paragraph(sequence(bold('Failed'), normal(' executing '), bold(env.ACTION), normal(" job for repository ${env.SRC_REP_KEY} MR ${env.PR_ID}")))
            }
            segments = sequence(segments, lineFeed())

            if (null != message) {
                segments = sequence(segments, normal(escapeMessage(message.toString())))
                segments = sequence(segments, lineFeed())
            }

            if (null != error) {
                segments = sequence(segments, paragraph(normal(escapeMessage(error.toString()))))
                segments = sequence(segments, lineFeed())
            }

            def escapeClosure = { text ->
                return escapeMessage(text)
            }
            def titleFormatterClosure = { title ->
                return bold("${title}: ")
            }
            def normalFormatterClosure = { text ->
                return normal(text)
            }
            def linkFormatterClosure = { name, url ->
                return link(name, url)
            }
            def lineClosure = {prefix, title, value ->
                if ( null == value ) {
                    return paragraph(sequence(normal(prefix), title))
                }
                else {
                    return paragraph(sequence(normal(prefix), title, value))
                }
            }
            def sequenceClosure = {previous, current ->
                return sequence(previous, current)
            }
            String notifications = Notifications.generateNotificationsText(ciConfig,
                                                                           jobConfig,
                                                                           env,
                                                                           null,
                                                                           '&nbsp;',
                                                                           '',
                                                                           ',',
                                                                           escapeClosure,
                                                                           titleFormatterClosure,
                                                                           normalFormatterClosure,
                                                                           linkFormatterClosure,
                                                                           lineClosure,
                                                                           sequenceClosure)
            segments += ',' + notifications

            //Generate json data file to load
            String jsonString = """
{
    "body": {
      "messageSegments" : [
         ${segments}
      ]
    },
    "feedElementType": "FeedItem",
    "subjectId": "${parentId}"
}
"""

            String chatterOrg = ciConfig['chatter']['chatterorgname']
            SfdxCLI.executeRequest(ciConfig, jobConfig, env, chatterOrg, 'POST', '/chatter/feed-elements', jsonString)
        }
    }

    /**
     * Notify about Job build status
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repKey
     * @param configBranch
     * @param state the new job state for the pull request (INPROGRESS, FAILED, SUCCESS)
     * @param message optional message to attach
     * @param error optional error object
     */
    static void notifyUsers(ciConfig, jobConfig, Map<String, String> env, String repKey, String configBranch, String state, String message, Object error) {
        if ( ( 'SUCCESS' == state ) || ( 'FAILED' == state ) ){
            if ( ! loginIntoOrg(ciConfig, jobConfig, env) ) {
                return
            }

            String org = null
            if ( (null != env.ORG) && (!env.ORG.trim().isEmpty()) ) {
                org = env.ORG
            }
            else
            if ( (null != repKey) && (null != configBranch) && (null != ciConfig['repkeys'][repKey]['branches'][configBranch])  ) {
                org = ciConfig['repkeys'][repKey]['branches'][configBranch]['sfdc']['org']
            }

            String parentId = null
            if ( null != org ) {
                if (null != ciConfig['orgs'][org]['chatter']) {
                    parentId = ciConfig['orgs'][org]['chatter']['parentid']
                }
            }
            if ( null == parentId ) {
                parentId = ciConfig['chatter']['defaultparentId']
            }

            String segments
            if ( 'SUCCESS' == state ) {
                String successWarning = jobConfig['SUCCESSWARNING']
                if ( null == successWarning ) {
                    segments = paragraph(sequence(bold('Successfully'), normal(' executed '), bold(env.ACTION), normal(' job')))
                }
                else {
                    segments = paragraph(sequence(bold('Successfully'), normal(' executed '), bold(env.ACTION), normal(' job, but with warnings.')))
                }
            }
            else
            /*if ( 'FAILED' == state )*/ {
                segments = paragraph(sequence(bold('Failed'), normal(' executing '), bold(env.ACTION), normal(' job')))
            }
            segments = sequence(segments, lineFeed())

            if (null != message) {
                segments = sequence(segments, normal(escapeMessage(message.toString())))
                segments = sequence(segments, lineFeed())
            }

            if (null != error) {
                segments = sequence(segments, paragraph(normal(escapeMessage(error.toString()))))
                segments = sequence(segments, lineFeed())
            }

            def escapeClosure = { text ->
                return escapeMessage(text)
            }
            def titleFormatterClosure = { title ->
                return bold("${title}: ")
            }
            def normalFormatterClosure = { text ->
                return normal(text)
            }
            def linkFormatterClosure = { name, url ->
                return link(name, url)
            }
            def lineClosure = {prefix, title, value ->
                if ( null == value ) {
                    return paragraph(sequence(normal(prefix), title))
                }
                else {
                    return paragraph(sequence(normal(prefix), title, value))
                }
            }
            def sequenceClosure = {previous, current ->
                return sequence(previous, current)
            }
            String notifications = Notifications.generateNotificationsText(ciConfig,
                                                                           jobConfig,
                                                                           env,
                                                                           null,
                                                                           '&nbsp;',
                                                                           '',
                                                                           ',',
                                                                           escapeClosure,
                                                                           titleFormatterClosure,
                                                                           normalFormatterClosure,
                                                                           linkFormatterClosure,
                                                                           lineClosure,
                                                                           sequenceClosure)
            segments += ',' + notifications

            //Generate json data file to load
            String jsonString = """
{
    "body": {
      "messageSegments" : [
         ${segments}
      ]
    },
    "feedElementType": "FeedItem",
    "subjectId": "${parentId}"
}
"""

            String chatterOrg = ciConfig['chatter']['chatterorgname']
            SfdxCLI.executeRequest(ciConfig, jobConfig, env, chatterOrg, 'POST', '/chatter/feed-elements', jsonString)
        }
    }

    /**
     * Notify about a scratch org pool member is assigned to a user.
     * Attention: This requires that an email address is used for USEDBY,
     * but this is never validated.
     * But how to do that as Salesforce user names are looking like email addresses?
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
        if ( ! loginIntoOrg(ciConfig, jobConfig, env) ) {
            return
        }
        String chatterOrg = ciConfig['chatter']['chatterorgname']

        //Find the Id of the user to notify in Chatter org
        String emailAddress = env.USEDBY
        String address = emailAddress.replaceAll(/'/, "\\'").replaceAll(/"/, '\"')
        Map<String,String> users = SfdxCLI.getUsersByEmailAddress(ciConfig, jobConfig, env, chatterOrg, address)

        if ( (null != users) && (0 < users.size()) ) {
            //There could be multiple users for the same email address.
            //Inform max 9 users (as this is a limit when sending direct messages
            //And the user that is authenticated in Chatter cannot get a
            //direct message.
            String userIdsAsString = ''
            int size = 0

            Map<String, Object> chatterOrgInfos = SfdxCLI.getOrgInfos(chatterOrg)
            String chatterOrgUser = chatterOrgInfos.get('username')
            System.out.println("Currently logged in Chatter user is ${chatterOrgUser}.")

            users.each(user -> {
                if (chatterOrgUser != user.value) {
                    if (9 >= size) {
                        if (0 < userIdsAsString.length()) {
                            userIdsAsString += ','
                        }
                        userIdsAsString += '"' + user.key + '"'
                        size++
                    }
                    else {
                        System.out.println("Can message about checked out pool org to max. 9 users, but there are more users with email address ${emailAddress} in Chatter org ${chatterOrg}. Send only to the first 9 users.")
                    }
                }
                else {
                    System.out.println("Skip sending the message about checked out pool org to the same user which is authenticated in org ${chatterOrg} (${chatterOrgUser}).")
                }
            })

            if ( !userIdsAsString.isEmpty() ) {
                System.out.println('Chatter users for email address are ' + env.USEDBY + ' is: ' + userIdsAsString)

                String orgDefinitionFile = env.ORGDEFINITIONFILE.replaceAll("\\\\", '/')
                String userDefinitionFile = (null == env.USERDEFINITIONFILE || env.USERDEFINITIONFILE.trim().isEmpty()) ? '-' : env.USERDEFINITIONFILE.replaceAll("\\\\", '/')
                String postfix = (null == env.POSTFIX || env.POSTFIX.trim().isEmpty()) ? '-' : env.POSTFIX

                String segments = paragraph(normal("Successfully checked out scratch org from pool."))
                segments = sequence(segments, lineFeed())
                segments = sequence(segments, paragraph(normal('Pool information: ')))
                segments = sequence(segments, lineFeed())
                segments = sequence(segments, paragraph(sequence(normal('SRC_REP_KEY: '), normal(env.SRC_REP_KEY))))
                segments = sequence(segments, paragraph(sequence(normal('BRANCH: '), normal(env.BRANCH))))
                segments = sequence(segments, paragraph(sequence(normal('ORGDEFINITIONFILE: '), normal(orgDefinitionFile))))
                segments = sequence(segments, paragraph(sequence(normal('USERDEFINITIONFILE: '), normal(userDefinitionFile))))
                segments = sequence(segments, paragraph(sequence(normal('POSTFIX: '), normal(postfix))))
                segments = sequence(segments, lineFeed())
                segments = sequence(segments, paragraph(normal('Org information: ')))
                segments = sequence(segments, lineFeed())
                segments = sequence(segments, paragraph(sequence(normal('Login URL: '), normal(loginURL))))
                segments = sequence(segments, paragraph(sequence(normal('User name: '), normal(userName))))
                segments = sequence(segments, paragraph(sequence(normal('Password: '), normal(password))))
                segments = sequence(segments, paragraph(sequence(normal('Contains: '), normal(contains))))

                //Generate json data file to load
                String jsonString = """
{
    "body": {
      "messageSegments" : [
         ${segments}
      ]
    },
    "capabilities":{
      "directMessage":{
         "membersToAdd": [${userIdsAsString}],
         "subject": "Scratch org checked out from pool"
      }
    },
    "feedElementType":"FeedItem"
}
"""

                SfdxCLI.executeRequest(ciConfig, jobConfig, env, chatterOrg, 'POST', '/chatter/feed-elements', jsonString)
            }
            else {
                System.out.println("No user to inform found in org ${chatterOrg} with email address ${emailAddress} that is not the currently logged in user ${chatterOrgUser}.")
            }
        }
        else {
            System.out.println("Could not find any user in org ${chatterOrg} with email address ${emailAddress}. Do not notify any user about checked out pool org.")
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
        if ( ! loginIntoOrg(ciConfig, jobConfig, env) ) {
            return
        }

        String parentId = ciConfig['chatter']['defaultparentId']

        String segments = paragraph(normal("The following org will expire soon: "))

        String orgsContent = ''
        String orgSegments = ''
        scratchOrgs.each { scratchOrg ->
            if (!orgsContent.trim().isEmpty()) {
                orgsContent += '<p></p>'
                orgSegments = sequence(orgSegments, lineFeed())
            }
            orgSegments = sequence(orgSegments, paragraph(sequence(normal('Org name: '), normal(scratchOrg.OrgName))))
            orgSegments = sequence(orgSegments, paragraph(sequence(normal('Login Url: '), normal(scratchOrg.LoginUrl))))
            orgSegments = sequence(orgSegments, paragraph(sequence(normal('User email: '), normal(scratchOrg.SignupEmail))))
            orgSegments = sequence(orgSegments, paragraph(sequence(normal('User namee: '), normal(scratchOrg.SignupUsername))))
            orgSegments = sequence(orgSegments, paragraph(sequence(normal('Expiration date: '), normal(scratchOrg.ExpirationDate))))
        }
        segments = sequence(segments, orgSegments)

        //Generate json data file to load
        String jsonString = """
{
    "body": {
      "messageSegments" : [
         ${segments}
      ]
    },
    "feedElementType": "FeedItem",
    "subjectId": "${parentId}"
}
"""

        String chatterOrg = ciConfig['chatter']['chatterorgname']
        SfdxCLI.executeRequest(ciConfig, jobConfig, env, chatterOrg, 'POST', '/chatter/feed-elements', jsonString)
    }

    /**
     * Login into Chatter org
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @return
     */
    private static boolean loginIntoOrg(ciConfig, jobConfig, Map<String, String> env) {
        String chatterOrg = ciConfig['chatter']['chatterorgname']
        //Login into Chatter if needed
        if ( null == SfdxCLI.getOrgInfos(chatterOrg) ) {
            try {
                SfdxCLI.loginIntoOrg(ciConfig, jobConfig, env, env.ABSSOURCEDIR, chatterOrg)
                return true
            }
            catch (err) {
                System.out.println('Failed to authenticate against Chatter org ' + chatterOrg + '. Chatter messages are not send.')
                return false
            }
        }
        return true
    }

    public static String paragraph(String content) {
        return """{
            "markupType" : "Paragraph",
            "type" : "MarkupBegin"
        },
        ${content},
        {
            "markupType" : "Paragraph",
            "type" : "MarkupEnd"
        }"""
    }

    public static String lineFeed() {
        return """{
            "markupType" : "Paragraph",
            "type" : "MarkupBegin"
        },
        {
            "markupType" : "Paragraph",
            "type" : "MarkupEnd"
        }"""
    }

    public static String sequence(String... elements) {
        String sequence = ''
        if ( (null != elements) && (0 < elements.length) ) {
            for (int counter = 0; counter < elements.length; counter++) {
                if ( 0 < sequence.length()) {
                    sequence += ",\n        "
                }
                sequence += elements[counter]
            }
        }
        return sequence
    }

    public static String link(String title, String url) {
        return normal(title + ' (') + """,
        {
            "type": "Link",
            "url": "${url}"
        },
        """ +
        normal(')')
    }

    public static String normal(String content) {
        return """{
            "text" : "${content}",
            "type" : "Text"
        }"""
    }

    public static String bold(String content) {
        return """{
            "markupType" : "Bold",
            "type" : "MarkupBegin"
        },
        """ +
        normal(content) + """,
        {
            "markupType" : "Bold",
            "type" : "MarkupEnd"
        }"""
    }
}
