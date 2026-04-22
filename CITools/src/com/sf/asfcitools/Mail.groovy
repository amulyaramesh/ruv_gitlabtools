package com.sf.asfcitools

import javax.mail.Message
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage

class Mail {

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
            String sentFrom = ciConfig['orgs'][org]['mail']['sentfrom']
            String sentTos = ciConfig['orgs'][org]['mail']['sentto']
            String sentCCs = ciConfig['orgs'][org]['mail']['sentccs']
            String sentBCCs = ciConfig['orgs'][org]['mail']['sentbccs']
            String mimeType = 'text/plain'

            String sendMessages = ''
            if ( 'SUCCESS' == state ) {
                String successWarning = jobConfig['SUCCESSWARNING']
                if ( null == successWarning ) {
                    sendMessages = "Successfully executed ${env.ACTION} job for repository ${env.SRC_REP_KEY} MR ${env.PR_ID}"
                }
                else {
                    sendMessages = "Successfully executed ${env.ACTION} job for repository ${env.SRC_REP_KEY} MR ${env.PR_ID}, but with warnings."
                }
            }
            else
            /*if ( 'FAILED' == state )*/ {
                sendMessages = "Failed executing ${env.ACTION} job for repository ${env.SRC_REP_KEY} MR ${env.PR_ID}"
            }
            String title = sendMessages
            sendMessages += '\n'

            if (null != message) {
                if (0 < sendMessages.length()) {
                    sendMessages += '\n'
                }
                sendMessages += message.toString()
                sendMessages += '\n'
            }

            if (null != error) {
                if (0 < sendMessages.length()) {
                    sendMessages += '\n'
                }
                sendMessages += error.toString()
                sendMessages += '\n'
            }

            def escapeClosure = { text ->
                return text
            }
            def titleFormatterClosure = { title_ ->
                return "${title_}: "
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
            String notifications = Notifications.generateNotificationsText(ciConfig,
                                                                           jobConfig,
                                                                           env,
                                                                           null,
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

            sendMail(ciConfig, jobConfig, env, title, sentFrom, sentTos, sentCCs, sentBCCs, sendMessages, mimeType)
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
     * @param message optional message to attach to the current build
     * @param error optional error object
     */
    static void notifyUsers(ciConfig, jobConfig, Map<String, String> env, String repKey, String configBranch, String state, String message, Object error) {
        if ( ( 'SUCCESS' == state ) || ( 'FAILED' == state ) ){
            String org = null
            if ( (null != env.ORG) && (! env.ORG.trim().isEmpty()) ){
                org = env.ORG
            }
            else
            if ( (null != repKey) && (null != configBranch) && (null != ciConfig['repkeys'][repKey]['branches'][configBranch]) ) {
                org = ciConfig['repkeys'][repKey]['branches'][configBranch]['sfdc']['org']
            }

            String sendMessages = ''
            if ('SUCCESS' == state) {
                String successWarning = jobConfig['SUCCESSWARNING']
                if ( null == successWarning ) {
                    sendMessages = "Successfully executed ${env.ACTION} job"
                }
                else {
                    sendMessages = "Successfully executed ${env.ACTION} job, but with warnings."
                }
            }
            else
            if ('FAILED' == state) {
                sendMessages = "Failed executing ${env.ACTION} job"
            }
            String title = sendMessages
            sendMessages += '\n'

            if (null != message) {
                if (0 < sendMessages.length()) {
                    sendMessages += '\n'
                }
                sendMessages += message.toString()
                sendMessages += '\n'
            }

            if (null != error) {
                if (0 < sendMessages.length()) {
                    sendMessages += '\n'
                }
                sendMessages += error.toString()
                sendMessages += '\n\n'
            }

            def escapeClosure = { text ->
                return text
            }
            def titleFormatterClosure = { title_ ->
                return "${title_}: "
            }
            def normalFormatterClosure = { name ->
                return name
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
            String notifications = Notifications.generateNotificationsText(ciConfig,
                                                                           jobConfig,
                                                                           env,
                                                                           null,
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

            String sentFrom = (null != org) ? ciConfig['orgs'][org]['mail']['sentfrom'] : ciConfig['mail']['defaultsentfrom']
            if ( null == sentFrom ) {
                sentFrom = ciConfig['mail']['defaultsentfrom']
            }
            String sentTos = (null != org) ? ciConfig['orgs'][org]['mail']['senttos'] : ciConfig['mail']['defaultsenttos']
            if ( null == sentTos ) {
                sentTos = ciConfig['mail']['defaultsenttos']
            }
            String sentCCs = (null != org) ? ciConfig['orgs'][org]['mail']['sentccs'] : ciConfig['mail']['defaultsentccs']
            if ( null == sentCCs ) {
                sentCCs = ciConfig['mail']['defaultsentccs']
            }
            String sentBCCs = (null != org) ? ciConfig['orgs'][org]['mail']['sentbccs'] : ciConfig['mail']['defaultsentbccs']
            if ( null == sentBCCs ) {
                sentBCCs = ciConfig['mail']['defaultsentbccs']
            }
            String mimeType = 'text/plain'

            sendMail(ciConfig, jobConfig, env, title, sentFrom, sentTos, sentCCs, sentBCCs, sendMessages, mimeType)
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
        String org = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['sfdc']['org']
        String sentFrom = ciConfig['orgs'][org]['mail']['sentfrom']
        //String sentTos = ciConfig['orgs'][org]['mail']['sentto']
        String sentTos = env.USEDBY
        String mimeType = 'text/plain'

        String subject = 'Scratch org checked out from pool'
        String content = ''
        content +=   'Successfully checked out scratch org from pool.'
        content += '\n  Pool information:'
        content += '\n    SRC_REP_KEY: '          + env.SRC_REP_KEY
        content += '\n    BRANCH: '               + env.BRANCH
        content += '\n    ORGDEFINITIONFILE: '    + env.ORGDEFINITIONFILE
        content += '\n    USERDEFINITIONFILE: '   + env.USERDEFINITIONFILE
        content += '\n    POSTFIX: '              + env.POSTFIX
        content += '\n'
        content += '\n  Org information:'
        content += '\n    Login URL: '            + loginURL
        content += '\n    User name: '            + userName
        content += '\n    Password: '             + password
        content += '\n    Contains: '             + contains
        content += '\n'
        content += '\n Please change the password immediately.'

        sendMail(ciConfig, jobConfig, env, subject, sentFrom, sentTos, null, null, content, mimeType)
    }

    /**
     * Notify users about an org that expires soon
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param scratchOrgs
     */
    static void warnForExpiringOrgs(ciConfig, jobConfig, Map<String, String> env, scratchOrgs) {
        String sentFrom = ciConfig['mail']['defaultsentfrom']
        String sentTos = ciConfig['mail']['defaultsenttos']
        String mimeType = 'text/plain'

        String subject = 'Warn because some orgs expire soon'
        String content = 'The following org will expire soon:'
        List<String> tosList = sentTos.split(/\s*[;,]\s*/)
        scratchOrgs.each { scratchOrg ->
            if ( ! tosList.contains(scratchOrg)) {
                if ( (null != sentTos) && (!sentTos.trim().isEmpty()) ) {
                    sentTos += ';'
                }
                else {
                    sentTos = ''
                }
                sentTos += scratchOrg['SignupEmail']
            }
            content += '\n\n'
            content += '\nOrg name: '              + scratchOrg.OrgName
            content += '\nLogin Url: '             + scratchOrg.LoginUrl
            content += '\nUser email: '            + scratchOrg.SignupEmail
            content += '\nUser name: '             + scratchOrg.SignupUsername
            content += '\nExpiration date: '       + scratchOrg.ExpirationDate
        }

        sendMail(ciConfig, jobConfig, env, subject, sentFrom, sentTos, null, null, content, mimeType)
    }

    /**
     * Send mail
     * GMail:
     *   Activate SMTP (In Gmail Settings / All settins / Tab "Forward and pop/imap" )
     *   Allow less secure applications (https://myaccount.google.com/security?hl=de)
     *   smtp.gmail.com / 587
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param subject
     * @param sentFrom
     * @param sentTos
     * @param sentCCs
     * @param sentBCCs
     * @param content
     * @param mimeType
     */
    static void sendMail(ciConfig, jobConfig, Map<String, String> env, String subject, String sentFrom, String sentTos, String sentCCs, String sentBCCs, String content, String mimeType) {
        String smtpHost = ciConfig['mail']['smtphost']
        String smtpPort = ciConfig['mail']['smtpport']
        String smtpAuth = ciConfig['mail']['smtauth']
        String smtpStartTls = ciConfig['mail']['smtstarttls']
        String debug = ciConfig['mail']['debug']
        String sender = ciConfig['mail']['sender']
        String passwordId = ciConfig['mail']['passwordid']
        String password = env.get(passwordId)

        Properties properties = System.getProperties()
        properties.setProperty('mail.smtp.host', smtpHost)
        properties.setProperty('mail.smtp.port', smtpPort)
        properties.setProperty('mail.smtp.auth', smtpAuth)
        properties.setProperty('mail.smtp.starttls.enable', smtpStartTls)
        properties.setProperty('mail.debug', debug)

        Session session = Session.getInstance(properties)
        try {
            MimeMessage mimeMessage = new MimeMessage(session)
            mimeMessage.setFrom(new InternetAddress(sender))
            if ( (null != sentTos) && (! sentTos.trim().isEmpty()) ) {
                sentTos.split(/\s*[;,]\s*/).each(){ sentTo ->
                    mimeMessage.addRecipient(Message.RecipientType.TO, new InternetAddress(sentTo))
                }
            }
            if ( (null != sentCCs) && (! sentCCs.trim().isEmpty()) ) {
                sentCCs.split(/\s*[;,]\s*/).each(){ sentCC ->
                    mimeMessage.addRecipient(Message.RecipientType.CC, new InternetAddress(sentCC) )
                }
            }
            if ( (null != sentBCCs) && (! sentBCCs.trim().isEmpty()) ) {
                sentBCCs.split(/\s*[;,]\s*/).each(){ sentBCC ->
                    mimeMessage.addRecipient(Message.RecipientType.BCC, new InternetAddress(sentBCC) )
                }
            }
            mimeMessage.setSubject(subject)
            mimeMessage.setContent(content, mimeType)
            if ( (null != mimeMessage.getAllRecipients()) && (0 < mimeMessage.getAllRecipients().size()) ) {
                if (smtpAuth && ('true' == smtpAuth)) {
                    System.out.println('Mail sent message as ' + sender + ' with subject ' + subject)
                    Transport.send(mimeMessage, sender, password)
                }
                else {
                    System.out.println('Mail sent message with subject ' + subject)
                    Transport.send(mimeMessage)
                }
            }
            else {
                System.out.println('Skip sending mail with subject ' + subject + ' as there are no recipients.')
            }
        }
        catch(Exception e) {
            System.out.println('Failed to send mail "' + subject + '". Result is ' + e.toString())
        }
    }
}
