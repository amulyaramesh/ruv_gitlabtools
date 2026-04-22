package com.sf.asfcitools

import groovy.json.JsonSlurper

import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * A single notification to be used in different channels (Slack, Teams, Job log, ...)
 */
class Notification {
    //The key to uniquely identify this notification
    String key
    //The title to be used when this notification is printed
    //Should not contain a colon (:)!
    String title
    //From where to get the value. There should be one variable only, and it typically starts with .env or .jobConfig.
    Object variable
    //How to format the value in case it is a map or a list of maps.
    //The format can be a text referencing .env and .jobConfig, but in case the value is a map or an array of maps
    //it can also be a key from the map (prefixed with .).
    //Multiple placeholder in the lines can be separated by ;. But attention: this works only for formats that do not
    //result in jsons like for Chatter.
    //For Urls, specify from where to get the name, followed by :, followed by definition from where to get the url.
    String format = null

    Notification(String key, String title, String variable, String format = null) {
        this.key = key
        this.title = title
        this.variable = variable
        this.format = format
    }
}

/**
 * The notifications to be used in different channels (Slack, Teams, Job log, ...)
 */
class Notifications {
    private static List<Notification> notifications = new ArrayList<>()
    static {
        notifications.add(new Notification('STARTED_AT', 'Started at', 'jobConfig.STARTED_AT_STRING'))
        notifications.add(new Notification('CURRENT_TIME', 'Current time', 'jobConfig.CURRENT_TIME_STRING'))

        notifications.add(new Notification('ACTION', 'Action', 'env.ACTION'))
        notifications.add(new Notification('ORG', 'Org', 'jobConfig.ORG'))
        notifications.add(new Notification('PROJECT', 'Project', 'env.PROJECT_ID:jobConfig.PROJECT_URL'))
        notifications.add(new Notification('JOB', 'Job', 'env.JOB_ID:jobConfig.JOB_URL'))
        notifications.add(new Notification('REPOSITORY', 'Repository', 'jobConfig.REPOSITORY_NAME:jobConfig.REPOSITORY_URL'))
        notifications.add(new Notification('PR', 'PR', 'env.PR_ID:jobConfig.PR_URL'))
        notifications.add(new Notification('FROM_HASH', 'From commit', 'jobConfig.FROM_HASH_LABEL:jobConfig.FROM_HASH_URL'))
        notifications.add(new Notification('FROM_BRANCH', 'From branch', 'env.FROM_BRANCH:jobConfig.FROM_BRANCH_URL'))
        notifications.add(new Notification('TO_BRANCH', 'To branch', 'env.TO_BRANCH:jobConfig.TO_BRANCH_URL'))
        notifications.add(new Notification('BRANCH', 'Branch', 'jobConfig.BRANCH_NAME:jobConfig.BRANCH_URL'))
        notifications.add(new Notification('VERSIONRANGE', 'Version range', 'jobConfig.VERSIONRANGELABEL'))
        notifications.add(new Notification('CHECKONLY', 'Check only', 'env.CHECKONLY'))
        notifications.add(new Notification('TESTLEVELenv', 'Test level', 'env.TESTLEVEL'))
        notifications.add(new Notification('TESTLEVELjobConfig', 'Test level', 'jobConfig.TESTLEVEL'))
        notifications.add(new Notification('RUNTESTSenv', 'Run tests', 'env.RUNTESTS'))
        notifications.add(new Notification('RUNTESTSjobConfig', 'Run tests', 'jobConfig.RUNTESTS'))
        notifications.add(new Notification('STEPSTOEXECUTE', 'Steps to execute', 'env.STEPSTOEXECUTE'))
        notifications.add(new Notification('DEPENDENCIESTOHANDLE', 'Dependencies to handle', 'env.DEPENDENCIESTOHANDLE'))
        notifications.add(new Notification('VALIDATEDDEPLOYREQUESTIDSinstall', 'Validated deployment request Ids', 'env.VALIDATEDDEPLOYREQUESTIDS'))
        notifications.add(new Notification('VALIDATEDDEPLOYREQUESTIDSprdeploy', 'Validated deployment request Ids', 'jobConfig.VALIDATEDDEPLOYREQUESTIDS'))
        notifications.add(new Notification('TAGenv', 'Tag', 'jobConfig.TAG_LABEL'))

        notifications.add(new Notification('DEPENDENCIESjobConfig', 'Dependency', 'jobConfig.DEPENDENCIES', 'Label: %.label%;Version number: %.versionNumber%;Tag: %.tag%;Version range: %.versionRange%;Description: %.description%'))

        notifications.add(new Notification('CODEANALYZERRESULTS', 'Code Analyzer results (all)', 'jobConfig.CODEANALYZERRESULTS', 'Code Analyzer found violations: Critical: %.Critical%, High: %.High%, Moderate: %.Moderate%, Low: %.Low%, Info: %.Info%. For more details see Code Analyzer report files.'))
        notifications.add(new Notification('CODEANALYZERNEWRESULTS', 'Code Analyzer results (new)', 'jobConfig.CODEANALYZERNEWRESULTS', 'Code Analyzer found new violations: Critical: %.Critical%, High: %.High%, Moderate: %.Moderate%, Low: %.Low%, Info: %.Info%. For more details see Code Analyzer report files.'))

        notifications.add(new Notification('COMMIT', 'Commit', 'jobConfig.COMMIT', '%.label:.url%'))
        notifications.add(new Notification('TAGjobConfig', 'Tag', 'jobConfig.TAG', '%.label:.url%'))
        notifications.add(new Notification('VALIDATEDDEPLOYMENTS', 'Validated deployment', 'jobConfig.VALIDATEDDEPLOYMENTS', '%.name:.url%'))
        notifications.add(new Notification('DEPLOYMENTS', 'Deployment', 'jobConfig.DEPLOYMENTS', '%.name:.url%'))
        notifications.add(new Notification('TESTRUNS', 'Test run', 'jobConfig.TESTRUNS', '%.name:.url%'))
        notifications.add(new Notification('TESTRESULTS', 'Test results', 'jobConfig.TESTRESULTS', 'Tests %.outcome%: %.passing% tests succeeded, %.failing% tests failed.'))
        notifications.add(new Notification('ORBBRANCHCOMPARISONRESULTS', 'Org-branch comparison results', 'jobConfig.ORBBRANCHCOMPARISONRESULTS', 'Added in org: %.added%, changed: %.changed%, removed in org: %.removed%, '))
        notifications.add(new Notification('SUCCESSWARNING', 'Warning', 'jobConfig.SUCCESSWARNING'))
        notifications.add(new Notification('FAILINGCODEANALYZERVIOLATIONSsuccess', 'Compliance check', 'jobConfig.FAILINGCODEANALYZERVIOLATIONSsuccess', 'Success: Right now, there are %.violations% Code Analyzer violations with severity %.failingSeverity% or higher, which is less than the maximum of %.maxViolations%'))
        notifications.add(new Notification('FAILINGCODEANALYZERVIOLATIONSfailed', 'Compliance check', 'jobConfig.FAILINGCODEANALYZERVIOLATIONSfailed', 'Failed: Right now, there are %.violations% Code Analyzer violations with severity %.failingSeverity% or higher, which is more than the maximum of %.maxViolations%'))
        notifications.add(new Notification('FAILINGTESTSsuccess', 'Compliance check', 'jobConfig.FAILINGTESTSsuccess', 'Success: Right now, there are %.failingTests% failing tests reported by \'%.apexTestResultProvider%\' in %jobConfig.ORG%, which is less than the maximum of %.maxFailingTests%'))
        notifications.add(new Notification('FAILINGTESTSfailed', 'Compliance check', 'jobConfig.FAILINGTESTSfailed', 'Failed: Right now, there are %.failingTests% failing tests reported by \'%.apexTestResultProvider%\' in %jobConfig.ORG%, which is more than the maximum of %.maxFailingTests%'))
        notifications.add(new Notification('ORBBRANCHCOMPARISONsuccess', 'Compliance check', 'jobConfig.ORBBRANCHCOMPARISONsuccess', 'Success: Right now, there are no more differences between org and branch reported by \'%.compareResultProvider%\' than the allowed maximum'))
        notifications.add(new Notification('ORBBRANCHCOMPARISONfailed', 'Compliance check', 'jobConfig.ORBBRANCHCOMPARISONfailed', 'Failed: Right now, there are more differences between org and branch reported by \'%.compareResultProvider%\' than the allowed maximum'))
        notifications.add(new Notification('SINGLECLASS_COVERAGEVIOLATIONS', 'Single class coverage violations', 'jobConfig.SINGLECLASS_COVERAGEVIOLATIONS', '%.name%: %.value%'))

        notifications.add(new Notification('ARTIFACTS', 'Artifact', 'jobConfig.ARTIFACTS', '%.name:.url%'))
    }

    /**
     * Add an artifact to the list of artifacts stored in the jobConfig.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param name
     */
    public static void addArtifactNotificationToJobConfig(ciConfig, jobConfig, Map<String, String> env, String name) {
        List<Map<String, String>> artifacts = jobConfig['ARTIFACTS']
        if ( null == artifacts ) {
            artifacts = new ArrayList<>()
        }
        Map<String, String> artifact = new HashMap<>()
        String repository = ciConfig['repkeys'][env.SRC_REP_KEY]['srcrep']
        artifact.put('name', name)
        artifact.put('url', CI.getUIJobArtifactUrl(ciConfig, jobConfig, env, repository, name))
        artifacts.add(artifact)
        jobConfig['ARTIFACTS'] = artifacts
    }

    /**
     * Add all artifacts matching to a pattern to the list of artifacts stored in the jobConfig.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param tempDir
     * @param artifactsPattern
     */
    public static void addArtifactsNotificationToJobConfig(ciConfig, jobConfig, Map<String, String> env, String baseDir, String tempDir, String artifactsPattern) {
        String pattern = artifactsPattern.replaceAll(/\./, '\\.').replaceAll(/\*/, '.*').replaceAll(/\$/, '\\$')
        String baseDir_ = baseDir.replaceAll('\\\\', '/')
        new File(tempDir).eachFile() { file ->
            if (file.getName().matches(pattern) ) {
                String relativeFilePath = file.getAbsolutePath().replaceAll('\\\\', '/')
                relativeFilePath = relativeFilePath.replace(baseDir_ + '/', '')
                Notifications.addArtifactNotificationToJobConfig(ciConfig, jobConfig, env, relativeFilePath)
            }
        }
    }

    /**
     * Add Code Analyzer results to the to the jobConfig.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param key
     * @param violations
     */
    static void addCodeAnalyserResultsNotificationToJobConfig(ciConfig, jobConfig, Map<String, String> env, String key, Map<String, Integer> violationsCountsBySeverityNames) {
        jobConfig[key] = violationsCountsBySeverityNames
    }

    /**
     * Add a link entry pointing to a commit to the jobConfig.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param containerId
     * @param key
     * @param name
     */
    public static void addCommitLinkNotificationToJobConfig(ciConfig, jobConfig, Map<String, String> env, String containerId, String key, String name) {
        Map<String, String> detail = jobConfig[key]
        if ( null == detail ) {
            detail = new HashMap<String, String>()
        }
        detail.put('name', name)
        String commitUrl = CI.getCommitUrl(ciConfig, jobConfig, env, name)
        if ( null != commitUrl ) {
            detail.put('url', commitUrl)
        }
        String label = CI.getCommitLabelForRef(ciConfig, jobConfig, env, containerId, name)
        detail.put('label', label)
        jobConfig[key] = detail
    }

    /**
     * Add a link entry to the jobConfig.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param key
     * @param name
     * @param url
     */
    public static void addLinkNotificationToJobConfig(ciConfig, jobConfig, Map<String, String> env, String key, String name, url) {
        Map<String, String> detail = jobConfig[key]
        if ( null == detail ) {
            detail = new HashMap<String, String>()
        }
        detail.put('name', name)
        if ( null != url ) {
            detail.put('url', url)
        }
        jobConfig[key] = detail
    }

    /**
     * Add new PMD result violations to the to the jobConfig.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param key
     * @param baseDir
     * @param resultsFileName
     */
    static void addNewPmdResultsNotificationToJobConfig(ciConfig, jobConfig, Map<String, String> env, String key, String baseDir, String resultsFileName) {
        /*
        Found 1 violated files with 6 violations
          Found 0 violations with priority 1.
          Found 6 violations with priority 2.
          Found 0 violations with priority 3.
          Found 0 violations with priority 4.
          Found 0 violations with priority 5.
         */
        String resultsFilePath = FileTools.joinPath([baseDir, resultsFileName])
        Pattern finalPattern = Pattern.compile('\\s+Found\\s+(\\d+)\\s+violation(?:s)?\\s+with\\s+priority\\s+(\\d+)\\.', Pattern.CASE_INSENSITIVE)
        File resultsFile = new File(resultsFilePath)
        if ( resultsFile.exists() ) {
            Map<String, String> details = jobConfig[key]
            if (null == details) {
                details = new LinkedHashMap<>()
            }
            resultsFile.withReader { reader ->
                StringBuffer fileContent = null
                String line
                boolean stop = false
                while ((!stop) && (line = reader.readLine()) != null) {
                    Matcher matcher = line =~ finalPattern
                    if (matcher.find()) {
                        Integer count = Integer.parseInt(matcher.group(1))
                        String prio = matcher.group(2)
                        stop = ("5" == prio)
                        details.put("prio" + prio + "Violations", count)
                    }
                }
            }
            jobConfig[key] = details
        }
        else {
            Output.logWarn("Warning: could not find ${resultsFilePath}.")
        }
    }

    /**
     * Add org-branch comparison results to the to the jobConfig.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param key
     * @param baseDir
     */
    public static void addOrgBranchComparisonResultsNotificationToJobConfig(ciConfig, jobConfig, Map<String, String> env, String key, String baseDir) {
        String resultsFilePath = FileTools.joinPath([baseDir, 'compareorgbranch.json'])
        File resultsFile = new File(resultsFilePath)
        if ( resultsFile.exists() ) {
            JsonSlurper slurper = new JsonSlurper()
            Object compareResult = slurper.parse(resultsFile)

            Map<String, String> details = jobConfig[key]
            if (null == details) {
                details = new HashMap<>()
            }
            details.put('added', compareResult['summary']['added'])
            details.put('changed', compareResult['summary']['changed'])
            details.put('removed', compareResult['summary']['removed'])

            jobConfig[key] = details
        }
        else {
            Output.logWarn("Warning: could not find ${resultsFilePath}.")
        }
    }

    /**
     * Add a org link to the list of links stored in the jobConfig.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param key
     * @param names
     * @param getLinkClosure closure to convert a link name into a link
     * @param org
     */
    public static void addOrgLinksNotificationToJobConfig(ciConfig, jobConfig, Map<String, String> env, String key, List<String> names, getLinkClosure, String org) {
        if ( null != names ) {
            if (0 < names.size()) {
                List<Map<String, String>> details = jobConfig[key]
                if (null == details) {
                    details = new ArrayList<>()
                }
                for (name in names) {
                    Map<String, String> detail = new HashMap<>()
                    detail.put('name', name)
                    if ( (null != getLinkClosure) && (null != org) ) {
                        String url = getLinkClosure(org, name)
                        if ( null != url ) {
                            detail.put('url', url)
                        }
                    }
                    else {
                        detail.put('url', 'Org not available')
                    }
                    details.add(detail)
                }
                jobConfig[key] = details
            }
        }
    }

    /**
     * Add PMD results to the to the jobConfig.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param key
     * @param baseDir
     * @param resultsFileBaseName
     */
    static void addPmdResultsNotificationToJobConfig(ciConfig, jobConfig, Map<String, String> env, String key, String baseDir, String resultsFileBaseName) {
        String pmdFilePath = FileTools.joinPath([baseDir, resultsFileBaseName +'.json'])
        File resultsFile = new File(pmdFilePath)
        if ( resultsFile.exists() ) {
            JsonSlurper slurper = new JsonSlurper()
            Object pmdReport = slurper.parse(resultsFile)

            Map<String, String> details = jobConfig[key]
            if (null == details) {
                details = new LinkedHashMap<>()
            }
            for (int i = 0; i < 5; i++) {
                details.put("prio" + (i+1) + "Violations", pmdReport['countPriorityViolations'][i])
            }
            jobConfig[key] = details
        }
        else {
            Output.logWarn("Warning: could not find ${pmdFilePath}.")
        }
    }

    /**
     * Add notifications for a single class coverage violation.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param key
     * @param coverageName
     * @param violationsCount
     */
    public static void addSingleClassCoverageViolationsToJobConfig(ciConfig, jobConfig, Map<String, String> env, String key, String coverageName, Integer violationsCount) {
        Map<String, Map<String, Integer>> details = jobConfig[key]
        if (null == details) {
            details = new LinkedHashMap()
            jobConfig[key] = details
        }

        Map<String, Integer> detail = new HashMap<>()
        detail.put('name', 'Count of violations')
        detail.put('value', violationsCount)
        details.put(coverageName, detail)
    }

    /**
     * Add a link entry pointing to a Git tag to the jobConfig.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param containerId
     * @param key
     * @param name
     */
    public static void addTagLinkNotificationToJobConfig(ciConfig, jobConfig, Map<String, String> env, String containerId, String key, String name) {
        Map<String, String> detail = jobConfig[key]
        if ( null == detail ) {
            detail = new HashMap<String, String>()
        }
        detail.put('name', name)
        String commitUrl = CI.getTagUrl(ciConfig, jobConfig, env, name)
        if ( null != commitUrl ) {
            detail.put('url', commitUrl)
        }
        String label = CI.getCommitLabelForRef(ciConfig, jobConfig, env, containerId, name)
        detail.put('label', label)
        jobConfig[key] = detail
    }

    /**
     * Add test results to the to the jobConfig.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param key
     * @param baseDir
     * @param testResultsPattern
     */
    public static void addTestResultsNotificationToJobConfig(ciConfig, jobConfig, Map<String, String> env, String key, String baseDir, String testResultsPattern) {
        String pattern = testResultsPattern.replaceAll(/\./, '\\.').replaceAll(/\*/, '.*').replaceAll(/\$/, '\\$')
        List<String> testResultsFiles = new ArrayList()
        new File(baseDir).eachFile() { file ->
            if (file.getName().matches(pattern) ) {
                testResultsFiles.push(file.getName())
            }
        }

        if ( 0 < testResultsFiles.size() ) {
            Map<String, Map<String, String>> details = jobConfig[key]
            if (null == details) {
                details = new LinkedHashMap<>()
            }

            testResultsFiles.forEach(testResultsPath -> {
                //Read the test results file
                JsonSlurper slurper = new JsonSlurper()
                Object testReport = slurper.parse(new File(FileTools.joinPath([baseDir, testResultsPath])))

                List<Map<Object, Object>>testProperties = testReport['testsuite'][0]['properties']
                Map<String, Object> testProps = new HashMap<>()
                testProperties.forEach(testProperty -> {
                    testProps.put(testProperty['name'], testProperty['value'])
                })

                Map<String, String> detail = new HashMap<>()
                detail.put('name', ((String)testResultsPath).replaceAll('.json', ''))
                detail.put('outcome', testProps['outcome'])
                detail.put('testsRan', testProps['testsRan'])
                detail.put('passing', testProps['passing'])
                detail.put('failing', testProps['failing'])
                detail.put('skipped', testProps['skipped'])
                detail.put('testStartTime', testProps['testStartTime'])
                detail.put('testRunCoverage', testProps['testRunCoverage'])
                detail.put('orgWideCoverage', testProps['orgWideCoverage'])
                details.put(detail['name'], detail)
            })

            jobConfig[key] = details
        }
    }

    /**
     * Generate the notification string using several closures.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param skippedNotificationKeys
     * @param space
     * @param prefix
     * @param lineFeed
     * @param escapeClosure
     * @param titleFormatterClosure
     * @param normalFormatterClosure
     * @param linkFormatterClosure
     * @param lineClosure
     * @param sequenceClosure
     * @return
     */
    public static String generateNotificationsText(ciConfig,
                                                   jobConfig,
                                                   Map<String, String> env,
                                                   List<String> skippedNotificationKeys,
                                                   String space,
                                                   String prefix,
                                                   String lineFeed,
                                                   escapeClosure,
                                                   titleFormatterClosure,
                                                   normalFormatterClosure,
                                                   linkFormatterClosure,
                                                   lineClosure,
                                                   sequenceClosure) {
        String resolved = ''
        for ( Notification notification : notifications ) {

            if ( (null != skippedNotificationKeys ) && skippedNotificationKeys.contains(notification.key) ) {
                continue
            }

            String title = (String)getValue(ciConfig, jobConfig, env, notification.title)
            Object value = getValue(ciConfig, jobConfig, env, notification.variable)

            if ( (null != title) && (null != value) ) {
                if ( value instanceof String ) {
                    String title_ = titleFormatterClosure(escapeClosure(title))
                    String valueString = (String)value
                    String linkName = getLinkName(ciConfig, jobConfig, env, notification.variable)
                    if ( null == linkName ) {
                        valueString = normalFormatterClosure(escapeClosure(valueString))
                    }
                    else {
                        if ( null == valueString ) {
                            valueString = normalFormatterClosure(escapeClosure(linkName))
                        }
                        else {
                            valueString = linkFormatterClosure(escapeClosure(linkName), escapeClosure(valueString))
                        }
                    }
                    if ( 0 < resolved.length() ) {
                        resolved += lineFeed
                    }
                    resolved += lineClosure(prefix, title_, valueString)
                }
                else
                if ( (value instanceof List) && (0 < ((List)value).size()) &&( ((List)value).get(0) instanceof String) ) {
                    String linkName = getLinkName(ciConfig, jobConfig, env, notification.variable)
                    String valueList = (List<String>)value
                    int counter = 0
                    for ( entry in valueList ) {
                        counter++
                        String title_ = titleFormatterClosure(escapeClosure("${title} ${counter}"))
                        if ( null == linkName ) {
                            entry = normalFormatterClosure(escapeClosure(entry))
                        }
                        else {
                            if ( null == entry ) {
                                entry = normalFormatterClosure(escapeClosure(linkName))
                            }
                            else {
                                entry = linkFormatterClosure(escapeClosure(linkName), escapeClosure(entry))
                            }
                        }
                        if ( 0 < resolved.length() ) {
                            resolved += lineFeed
                        }
                        resolved += lineClosure(prefix, title_, entry)
                    }
                }
                else
                if ( (value instanceof Map) && (0 < ((Map)value).values().size()) && (!(((Map)value).values()[0] instanceof Map)) ) {

                    if ( 0 < resolved.length() ) {
                        resolved += lineFeed
                    }
                    String title_ = titleFormatterClosure(escapeClosure(title))
                    resolved += lineClosure(prefix, title_, null)

                    Map<String, String> valueMap = (Map<String, String>)value
                    List<String> lines = notification.format.split(/\s*;\s*/)
                    for ( line in lines ) {
                        String newLine = resolvePlaceholder(ciConfig,
                                                            jobConfig,
                                                            env,
                                                            line,
                                                            valueMap,
                                                            escapeClosure,
                                                            titleFormatterClosure,
                                                            normalFormatterClosure,
                                                            linkFormatterClosure,
                                                            lineClosure,
                                                            sequenceClosure)
                        if ( null != newLine ) {
                            if (0 < resolved.length()) {
                                resolved += lineFeed
                            }
                            resolved += lineClosure("${prefix}${space}${space}", newLine, null)
                        }
                    }
                }
                else
                if ( (value instanceof List) && (0 < ((List)value).size()) && (((List)value).get(0) instanceof Map) ) {
                    List<Map<String, String>> valueListMap = (List<Map<String, String>>)value
                    int counter = 0
                    for ( valueMap in valueListMap ) {
                        counter++
                        if ( 0 < resolved.length() ) {
                            resolved += lineFeed
                        }
                        String title_ = titleFormatterClosure(escapeClosure("${title} ${counter}"))
                        resolved += lineClosure(prefix, title_, null)

                        List<String> lines = notification.format.split(/\s*;\s*/)
                        for ( line in lines ) {
                            String newLine = resolvePlaceholder(ciConfig,
                                                                jobConfig,
                                                                env,
                                                                line,
                                                                valueMap,
                                                                escapeClosure,
                                                                titleFormatterClosure,
                                                                normalFormatterClosure,
                                                                linkFormatterClosure,
                                                                lineClosure,
                                                                sequenceClosure)
                            if ( null != newLine ) {
                                if (0 < resolved.length()) {
                                    resolved += lineFeed
                                }
                                resolved += lineClosure("${prefix}${space}${space}", newLine, null)
                            }
                        }
                    }
                }
                else
                if ( (value instanceof Map) && (0 < ((Map)value).values().size()) && (((Map)value).values()[0] instanceof Map) ) {
                    Map<String, Map<String, String>> valueMapMap = (Map<String, Map<String, String>>)value
                    int counter = 0
                    for ( name in valueMapMap.keySet() ) {
                        Map<String, String> valueMap = valueMapMap.get(name)
                        if ( 0 < resolved.length() ) {
                            resolved += lineFeed
                        }
                        String title_ = titleFormatterClosure(escapeClosure("${title} ${name}"))
                        resolved += lineClosure(prefix, title_, null)

                        List<String> lines = notification.format.split(/\s*;\s*/)
                        for ( line in lines ) {
                            String newLine = resolvePlaceholder(ciConfig,
                                                                jobConfig,
                                                                env,
                                                                line,
                                                                valueMap,
                                                                escapeClosure,
                                                                titleFormatterClosure,
                                                                normalFormatterClosure,
                                                                linkFormatterClosure,
                                                                lineClosure,
                                                                sequenceClosure)
                            if ( null != newLine ) {
                                if (0 < resolved.length()) {
                                    resolved += lineFeed
                                }
                                resolved += lineClosure("${prefix}${space}${space}", newLine, null)
                            }
                        }
                    }
                }
            }
        }

        return resolved
    }

    /**
     * Resolves one placeholder
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param line
     * @param valueMap
     * @param escapeClosure
     * @param titleFormatterClosure
     * @param normalFormatterClosure
     * @param linkFormatterClosure
     * @param lineClosure
     * @param sequenceClosure
     * @return
     */
    private static String resolvePlaceholder(ciConfig, jobConfig, Map<String, String> env, String line, Map<String, String> valueMap = null,
                                             escapeClosure,
                                             titleFormatterClosure,
                                             normalFormatterClosure,
                                             linkFormatterClosure,
                                             lineClosure,
                                             sequenceClosure) {
        List<String> parts = line.split(/%/)
        String resolved = null
        parts.each {placeHolder ->
            if ( (null != placeHolder) && (!placeHolder.trim().isEmpty())) {
                String placeHolderValue = (String)getValue(ciConfig, jobConfig, env, placeHolder, valueMap)
                if ( placeHolder == placeHolderValue) {
                    placeHolderValue = normalFormatterClosure(escapeClosure(placeHolderValue))
                    resolved = sequenceClosure((null != resolved) ? resolved : '', placeHolderValue)
                }
                else
                if ( null != placeHolderValue ) {
                    String placeHolderlinkName = (String) getLinkName(ciConfig, jobConfig, env, placeHolder, valueMap)
                    if (null == placeHolderlinkName) {
                        placeHolderValue = normalFormatterClosure(escapeClosure(placeHolderValue))
                    }
                    else {
                        if (null == placeHolderValue) {
                            placeHolderValue = normalFormatterClosure(escapeClosure(placeHolderlinkName))
                        }
                        else {
                            placeHolderValue = linkFormatterClosure(escapeClosure(placeHolderlinkName), escapeClosure(placeHolderValue))
                        }
                    }
                    resolved = sequenceClosure((null != resolved) ? resolved : '', placeHolderValue)
                }
            }
        }
        return resolved
    }

    /**
     * Based on a placeHolder, find from where to get the value, and determine the value.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param placeHolder
     * @param mapValues
     * @return null if no value has been found
     */
    private static getValue(ciConfig, jobConfig, Map<String, String> env, String placeHolder, Map<String, String> mapValues = null) {

        //Return the placeholder if it is no real variable
        if ( (!placeHolder.startsWith('env.')) &&
             (!placeHolder.startsWith('jobConfig.')) &&
             (!placeHolder.startsWith('.')) &&
             (!placeHolder.contains(':env.')) &&
             (!placeHolder.contains(':jobConfig.')) &&
             (!placeHolder.contains(':.')) ) {
            return placeHolder
        }
        if ( (placeHolder.startsWith('. ')) ||
             (placeHolder.contains(':. ')) ) {
            return placeHolder
        }

        //Find the variable name in the placeholder
        Object value = null
        String variable = placeHolder
        if ( variable.contains(':')) {
            variable = variable.substring(variable.indexOf(':') + 1)
        }

        //Find the value for the variable
        if (variable.startsWith('env.')) {
            value = env[variable.substring(variable.indexOf('.') + 1)]
        }
        else
        if (variable.startsWith('jobConfig.')) {
            value = jobConfig[variable.substring(variable.indexOf('.') + 1)]
        }
        else
        if ( (null != mapValues) && (variable.startsWith('.')) && (null != mapValues.get(variable.substring(1))) ) {
            value = mapValues.get(variable.substring(1))
        }
        else {
            value = null
        }

        return value
    }

    /**
     * Based on a placeHolder, find from where to get the link value, and determine the link name.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param placeHolder
     * @param mapValues
     * @return null if there is no link
     */
    private static getLinkName(ciConfig, jobConfig, Map<String, String> env, String placeHolder, Map<String, String> mapValues = null) {
        if ( ! placeHolder.contains(':') ) {
            return null
        }

        String linkName = null
        String variable = placeHolder
        variable = variable.substring(0, variable.indexOf(':'))

        if (variable.startsWith('env.')) {
            linkName = env[variable.substring(variable.indexOf('.') + 1)]
        }
        else
        if (variable.startsWith('jobConfig.')) {
            linkName = jobConfig[variable.substring(variable.indexOf('.') + 1)]
        }
        else
        if ( (null != mapValues) && (variable.startsWith('.')) && (null != mapValues.get(variable.substring(1))) ) {
            linkName = mapValues.get(variable.substring(1))
        }
        else {
            linkName = null
        }

        return linkName
    }
}