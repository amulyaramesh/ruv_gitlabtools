package com.sf.asfcitools

import groovy.json.JsonOutput
import groovy.json.JsonSlurper

import java.util.regex.Pattern
import java.util.stream.Collectors

class SfdxCLI {

    /*
     * A map that contains all information about authenticated orgs
     * <ul>
     *     <li>Id</li>
     *     <li>accessToken</li>
     *     <li>instanceUrl</li>
     *     <li>username</li>
     *     <li>apiVersion</li>
     * </ul>
     */
    private static Map<String, Map<String, String>> orgInfos = new HashMap<>()

    /**
     * Adds a separate command line flag with the specified key for each
     * part in the string, while the string is comma-separated.
     * @param args
     * @param flag
     * @param value
     */
    static addMultipleFlags(List<String> args, String key, Object value) {
        if ( value ) {
            if ( !(value instanceof List) ) {
                String[] values = value.split(/\s*,\s*/)
                values.each { v ->
                    args.add(key)
                    args.add(v)
                }
            }
            else {
                String[] values = value
                values.each { v ->
                    args.add(key)
                    args.add(v)
                }
            }
        }
    }

    /**
     * Checkout a pool member
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param org
     * @return
     */
    static Object checkoutPoolMember(ciConfig, jobConfig, Map<String, String> env, String baseDir, String org) {
        String userName = (null != ciConfig['orgs'][org]) ? ciConfig['orgs'][org]['username'] : org

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:org:checkoutpoolmember',
                            '--target-dev-hub',
                            userName,
                            '--repository-key',
                            env.SRC_REP_KEY,
                            '--branch',
                            env.BRANCH,
                            '--org-definition-file',
                            env.ORGDEFINITIONFILE]
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if ( (null != env.USERDEFINITIONFILE) && (!env.USERDEFINITIONFILE.trim().isEmpty()) ) {
            commandList.add('--user-definition-file')
            commandList.add(env.USERDEFINITIONFILE.trim())
        }
        if ( (null != env.POSTFIX) && (!env.POSTFIX.trim().isEmpty()) ) {
            commandList.add('--post-fix')
            commandList.add(env.POSTFIX.trim())
        }
        commandList.add('--used-by')
        commandList.add(env.USEDBY.trim())
        if ( (null != env.PURPOSE) && (!env.PURPOSE.trim().isEmpty()) ) {
            commandList.add('--purpose')
            commandList.add(env.PURPOSE.trim())
        }
        commandList.add('--json')

        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        boolean logToStdOut = false
        boolean logToStdErr = false
        if ( ( null != env.SFDXCLIFLAGS ) && ( -1 != env.SFDXCLIFLAGS.indexOf('--verbose') ) ) {
            logToStdOut = true
            logToStdErr = true
        }
        String rMsg = ExecuteCommand.execCommandReturnStdout(baseDir, commandList, env, logToStdOut, logToStdErr)
        if ( ! rMsg.trim().isEmpty() ) {
            JsonSlurper slurper = new JsonSlurper()
            Object rObj = slurper.parseText(rMsg)
            //System.out.println('Checked out pool member result object is: ' + rObj)
            if (rObj.status != 0) {
                throw new RuntimeException('Checking out a pool member failed: ' + rMsg)
            }
            return rObj.result
        }
        else {
            throw new RuntimeException('Checking out a pool member failed.')
        }
    }

    /**
     * Compares an org with branch
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param filter
     * @param configDir
     * @param org
     */
    static void compareOrgWithBranch(ciConfig, jobConfig, Map<String, String> env, String baseDir, String filter, String configDir, String org) {
        String userName = ciConfig['orgs'][org]['username']
        String apiVersion = ciConfig['orgs'][org]['apiversion']

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:source:compareorgbranch',
                            '--target-org',
                            userName,
                            '--filter',
                            filter,
                            '--config-dir',
                            configDir,
                            '--revise-retrieve-result',
                            '--format',
                            'text',
                            '--format',
                            'csv',
                            '--format',
                            'json',
                            '--api-version',
                            apiVersion]
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))

        if (null != ciConfig['orgs'][org]['wait_retrieve']) {
            commandList.add('--wait')
            commandList.add(Integer.toString((Integer)ciConfig['orgs'][org]['wait_retrieve']))
        }

        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        int rc = ExecuteCommand.execCommandReturnExitCode(baseDir, commandList, env)
        if ( 0 != rc) {
            if ( (null != ciConfig['compareorgbranch'] ) &&
                 (null != ciConfig['compareorgbranch']['continueafterfailingdiff']) &&
                 (true != ciConfig['compareorgbranch']['continueafterfailingdiff']) ) {
                throw new RuntimeException('Error: SFDX compare org with branch failed with rc ' + rc + '. Check comparison results.')
            }
            else {
                Output.logWarn('Warning: SFDX compare org with branch failed: ' + rc + '. Check for comparison results.')
                if ( null == jobConfig['SUCCESSWARNING'] ) {
                    jobConfig['SUCCESSWARNING'] = 'Warning: SFDX compare org with branch failed with rc ' + rc + '. Check comparsion results.'
                }
                else {
                    jobConfig['SUCCESSWARNING'] += '; Warning: SFDX compare org with branch failed with rc ' + rc + '. Check comparsion results.'
                }
            }
        }
    }

    /**
     * Find whether a folder contains any metadata component that is related
     * to Apex and therefore Apex tests should be triggered
     * @param baseDir the basedir
     * @return true if any apex component exist.
     */
    static boolean containsApexRelatedComponents(String baseDir) {
        //See https://developer.salesforce.com/docs/atlas.en-us.api_meta.meta/api_meta/meta_deploy_running_tests.htm
        String[] patterns = [
                'classes',
                'components',
                'pages',
                'triggers',
                'objects',
                //see sharingRules folder: 'BaseSharingRule',
                'sharingRules',
                //see objects folder: 'CustomField',
                //see objects folder: 'CustomObject',
                'datacategorygroups',
                'flows',
                'installedPackages',
                //not found: 'NamedFilter',
                //see sharingRules folder: 'OwnerSharingRule',
                'permissionsets',
                'profiles',
                'queues',
                //see objects folder: 'RecordType',
                'remoteSiteSettings',
                'roles',
                //see objects folder: 'SharingReason',
                'territories',
                //see objects folder: 'Validation Rules',
                'workflows'
        ]

        return containsAnyComponentPattern(baseDir, patterns, '*/*/')
    }

    /**
     * Find whether a folder contains any metadata component with a pattern
     * @param baseDir the basedir
     * @param patterns the patterns to test
     * @return null if no related components have been found, otherwise the first pattern that matches.
     */
    static boolean containsAnyComponentPattern(String baseDir, String[] patterns, String prefix) {
        boolean containsAny = false
        new File(baseDir).eachDirRecurse() { file ->
            if (false == containsAny) {
                String prefixPattern = "${prefix}*"
                String prefixPatternTransformed = prefixPattern.replaceAll('\\.', '\\.').replaceAll('\\*', '[^\\/]+')
                prefixPatternTransformed = '^' + prefixPatternTransformed + '$'

                String fullPath = file.getAbsolutePath()
                fullPath = fullPath.replaceAll('\\\\', '/')
                String path = fullPath.replace(baseDir.replaceAll('\\\\', '/') + '/', '')

                if ( path.matches(prefixPatternTransformed) ) {
                    String dirName = file.getName()
                    if ( patterns.contains(dirName)) {
                        containsAny = true
                    }
                }
            }
        }
        return containsAny
    }

    /**
     * Find whether a folder contains only metadata component with a specific pattern / folder name.
     * @param baseDir the basedir
     * @param patterns the patterns to test
     * @param prefix
     * @return true if there are only components with those patterns
     */
    static boolean containsOnlyComponentPatterns(String baseDir, String[] patterns, String prefix) {
        boolean containsOnly = true
        new File(baseDir).eachDirRecurse() { file ->
            if (true == containsOnly) {
                String prefixPattern = "${prefix}*"
                String prefixPatternTransformed = prefixPattern.replaceAll('\\.', '\\.').replaceAll('\\*', '[^\\/]+')
                prefixPatternTransformed = '^' + prefixPatternTransformed + '$'

                String fullPath = file.getAbsolutePath()
                fullPath = fullPath.replaceAll('\\\\', '/')
                String path = fullPath.replace(baseDir.replaceAll('\\\\', '/') + '/', '')

                if ( path.matches(prefixPatternTransformed) ) {
                    String dirName = file.getName()
                    if ( ! patterns.contains(dirName)) {
                        containsOnly = false
                    }
                }
            }
        }
        return containsOnly
    }

    /**
     * Convert a Salesforce Id with length 18 to an Id with length 15.
     * @param id
     * @return
     */
    static String convertIdTo15(String id) {
        if ( null == id ) {
            return null
        }
        if ( 15 >= id.length() ) {
            return id
        }
        return id.substring(0, 15)
    }

    /**
     * Creates a package version, but does not promote it
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param packageDirectory
     * @param devHubUserName
     * @param installationKeyCredId
     * @return map with created package2 version build
     */
    static String createPackageVersion(ciConfig, jobConfig, Map<String, String> env, Object packageDirectory, String devHubUserName, String installationKeyCredId) {

        String baseDir = packageDirectory.absBaseDir
        String packageDir = packageDirectory.path
        String versionName = packageDirectory.versionName
        String versionNumber = packageDirectory.versionNumber
        String[] versionNumberParts = versionNumber.split(/\./)
        if ( null != versionName ) {
            versionName = versionName.replaceAll('%MAJOR%', versionNumberParts[0])
            versionName = versionName.replaceAll('%MINOR%', versionNumberParts[1])
            versionName = versionName.replaceAll('%PATCH%', versionNumberParts[2])
            versionName = versionName.replaceAll('%BUILD%', versionNumberParts[3])
        }

        String installationKeyCred = env.get(installationKeyCredId)
        if ( null == installationKeyCred ) {
            throw new RuntimeException('Could not find installation key for credential with Id ' + installationKeyCredId)
        }

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'package:version:create',
                            '--path',
                            packageDir,
                            '--definition-file',
                            'config/project-scratch-def.json',
                            '--installation-key',
                            installationKeyCred,
                            '--target-dev-hub',
                            devHubUserName,
                            '--code-coverage',
                            '--json']

        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if ( null != versionName ) {
            commandList.add('--version-name')
            commandList.add(versionName)
        }
        if ( null != env.TO_BRANCH ) {
            commandList.add('--branch')
            commandList.add(env.TO_BRANCH)
        }

        boolean logToStdOut = false
        boolean logToStdErr = false
        if ( ( null != env.SFDXCLIFLAGS ) && ( -1 != env.SFDXCLIFLAGS.indexOf('--verbose') ) ) {
            logToStdOut = true
            logToStdErr = true
        }
        String rMsg = ExecuteCommand.execCommandReturnStdout(baseDir, commandList, env, logToStdOut, logToStdErr)
        JsonSlurper slurper = new JsonSlurper()
        Object rObj = slurper.parseText(rMsg)
        //System.out.println('Package version creation result object is: ' + rObj)
        if (rObj.status != 0) {
            throw new RuntimeException('SFDX package version creation failed: ' + rObj.message)
        }

        Object requestResult = rObj.result
        String requestID = requestResult['Id']
        String requestStatus = requestResult['Status']
        command = [jobConfig['SFDX_COMMAND'],
                   'package:version:create:report',
                   '--package-create-request-id',
                   requestID,
                   '--target-dev-hub',
                   devHubUserName,
                   '--json']

        boolean stop = false
        int waitTime = 15000
        while (false == stop) {
            System.out.println('Package version creation is ' + requestStatus + ', wait ' + waitTime + ' seconds until request ' + requestID + ' is finished')
            rMsg = ExecuteCommand.execCommandReturnStdout(baseDir, Arrays.asList(command), env, logToStdOut, logToStdErr)
            rObj = slurper.parseText(rMsg)
            //System.out.println('Package version creation get object is: ' + rObj)
            requestResult = rObj.result
            requestStatus = (requestResult instanceof Map) ? requestResult['Status'] : requestResult[0]['Status']
            System.out.println('Package version creation is now ' + requestStatus)
            if ((requestStatus != 'Success') &&
                (requestStatus != 'Error')) {
                Thread.sleep(waitTime)
            }
            else {
                stop = true
            }
        }

        if (requestStatus == 'Error') {
            System.out.println('Package version creation result is: ' + requestResult)
            throw new RuntimeException('SFDX package version creation failed: ' + requestResult)
        }

        return requestResult
    }

    /**
     * Creates a delta deployment package with version information provided in Jenkins job
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param org
     * @param versionRange
     */
    static void createDeltaDeploymentPackage(ciConfig, jobConfig, Map<String, String> env, String baseDir, String org, String versionRange) {

        String userName = ciConfig['orgs'][org]['username']
        String apiVersion = ciConfig['orgs'][org]['apiversion']
        String orgSpecificMetadataPassphraseCredId = ciConfig['orgs'][org]['orgSpecificMetadataPassphrasecredid']

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:source:createdeltapackage',
                            '--target-org',
                            userName,
                            '--org',
                            org]

        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if ((null != versionRange) && (!versionRange.trim().isEmpty())) {
            commandList.add('--version-range')
            commandList.add(versionRange)
        }
        commandList.add('--api-version')
        commandList.add(apiVersion)
        String orgSpecificMetadataPassphrase = env.get(orgSpecificMetadataPassphraseCredId)
        if ((null != orgSpecificMetadataPassphrase) && (!orgSpecificMetadataPassphrase.trim().isEmpty())) {
            commandList.add('--org-specific-metadata-passphrase')
            commandList.add(orgSpecificMetadataPassphrase)
        }
        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        int rc = ExecuteCommand.execCommandReturnExitCode(baseDir, commandList, env)
        if (rc != 0) {
            throw new RuntimeException('SFDX Delta package creation failed: ' + rc)
        }
    }

    /**
     * Creates a scratch org
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param org
     * @return scratch org user name
     */
    static String createScratchOrg(ciConfig, jobConfig, Map<String, String> env, String baseDir, String org) {

        String devHubUserName = ciConfig['orgs'][org]['username']

        //Find the scratch org and user definition file
        //Support some fallbacks
        String orgDefinitionFile = FileTools.joinPath([baseDir, 'config', 'project-scratch-def-ci.json'])
        if (!new File(orgDefinitionFile).exists()) {
            orgDefinitionFile = FileTools.joinPath([baseDir, 'config', 'project-scratch-def.json'])
            if (!new File(orgDefinitionFile).exists()) {
                throw new RuntimeException('Could not find scratch org definition file config/project-scratch-def(-ci).json in ' + baseDir)
            }
        }
        String userDefinitionFile = FileTools.joinPath([baseDir, 'config', 'default-user-def-ci.json'])
        if (!new File(userDefinitionFile).exists()) {
            userDefinitionFile = FileTools.joinPath([baseDir, 'config', 'default-user-def.json'])
            if (!new File(userDefinitionFile).exists()) {
                Output.logWarn('Could not find user definition file config/default-user-def(-ci).json in ' + baseDir + '. Continue without setting user definitions.')
            }
        }

        String scratchOrgUserName

        //Support workaround in case the scratch org creation limit has been reached.
        if (true) {
            String[] command = [jobConfig['SFDX_COMMAND'],
                                'asfdx:org:create',
                                '--json',
                                '--wait',
                                '10',
                                '--duration-days',
                                '1',
                                '--org-definition-file',
                                orgDefinitionFile]

            List<String> commandList = new ArrayList<String>(Arrays.asList(command))
            if (new File(userDefinitionFile).exists()) {
                commandList.add('--user-definition-file')
                commandList.add(userDefinitionFile)
            }

            commandList.add('--target-dev-hub')
            commandList.add(devHubUserName)

            commandList.add('--type')
            commandList.add('scratch')

            List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
            for (String sfdxCLIFlag : sfdxCLIFlags) {
                if (!sfdxCLIFlag.trim().isEmpty()) {
                    commandList.add(sfdxCLIFlag.trim())
                }
            }

            String rMsg = ExecuteCommand.execCommandReturnStdout(baseDir, commandList, env)
            if (rMsg.trim().isEmpty()) {
                throw new RuntimeException('SFDX Scratch org creation failed')
            }
            JsonSlurper slurper = new JsonSlurper()
            Object rObj = slurper.parseText(rMsg)
            //System.out.println('Scratch org creation result object is: ' + rObj)
            if (rObj.status != 0) {
                throw new RuntimeException('SFDX Scratch org creation failed: ' + rMsg)
            }
            scratchOrgUserName = rObj.result.username
        }
        else {
            //Workaround in case the scratch org creation limit has been reached.
            //An existing  scratch org can be used when it got a Jenkins permission set
            //and Jenkins connected app incl. certificate, and this user has the Jenkins
            //permission set assigned.
            //Also comment out scratch org deletion!!!!!!!!!!!!!!
            def systemEnv = System.getenv()
            scratchOrgUserName = systemEnv.get('OVERCOMESCRATCHORGCREATIONLIMIT_USERNAME')
            String consumerKey= systemEnv.get('OVERCOMESCRATCHORGCREATIONLIMIT_CONNECTEDAPPCONSUMERKEY')
            String keyFileName = systemEnv.get('OVERCOMESCRATCHORGCREATIONLIMIT_CONNECTEDAPPJWTKEYFILE')
            String instanceUrl = systemEnv.get('OVERCOMESCRATCHORGCREATIONLIMIT_INSTANCEURL')
            System.out.println('################################################################')
            System.out.println('Scratch org creation limit reached, used hard-coded scratch org ' + scratchOrgUserName)
            System.out.println('################################################################')
            String[] command = [jobConfig['SFDX_COMMAND'],
                                'org:login:jwt',
                                '--client-id',
                                consumerKey,
                                '--username',
                                scratchOrgUserName,
                                '--jwt-key-file',
                                keyFileName,
                                '--instance-url',
                                instanceUrl]
            int rc = ExecuteCommand.execCommandReturnExitCode(baseDir, Arrays.asList(command), env)
            if (rc != 0) {
                throw new RuntimeException('SFDX org authorization failed')
            }
        }

        //System.out.println('Scratch org username is ' + scratchOrgUserName)
        return scratchOrgUserName
    }

    /**
     * Report all classes which do not match to a minimum coverage.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param coverageFileBaseName the full path of the test report
     * @param violatedCoverageReportFileBaseName
     * @param singleClassCoverageMin the minimum coverage expectation
     * @param changedClassNames a list of class names to consider. Only violations of these files are reported
     * @return number of violations with less than a minimum coverage
     */
    static Integer createSingleClassCoverageViolations(ciConfig, jobConfig, Map<String, String> env, String coverageFileBaseName, String violatedCoverageReportFileBaseName, Integer singleClassCoverageMin, List<String> changedClassNames) {

        //Find all class names which have to less coverage
        List<String> violatedClassNames = new ArrayList<>()
        String coverageFileNameJson = coverageFileBaseName + '.json'
        File coverageFileJson = new File(coverageFileNameJson)
        Object coverages
        if ( ! coverageFileJson.exists() ) {
            Output.logWarn("Warning: Missing apex test coverage report file ${coverageFileNameJson}. Continuing without coverage checks.")
        }
        else {
            JsonSlurper slurper = new JsonSlurper()
            coverages = slurper.parse(coverageFileJson)
            coverages.each { className, coverage ->
                String name = className
                if (name.startsWith('no-map/') ) {
                    name = name.substring(7)
                }
                if ( (null == changedClassNames) || (changedClassNames.contains(name)) ) {
                    if (('total' != className) && (null != coverage)) {
                        Object lines = coverage.lines
                        if (null != lines) {
                            String pct_ = lines.pct
                            if (null != pct_) {
                                Double pct = Double.parseDouble(pct_.replace('%', ''))
                                if (singleClassCoverageMin > pct) {
                                    violatedClassNames.add(className)
                                }
                            }
                        }
                    }
                }
            }
        }

        //Update json file and save as new file
        if ( coverageFileJson.exists() ) {
            def coveragesViolations = coverages.findAll { violatedClassNames.contains(it.key) }
            String coverageViolationsFileName = violatedCoverageReportFileBaseName + '.json'
            def coveragesViolationsText = JsonOutput.prettyPrint(JsonOutput.toJson(coveragesViolations))
            File coverageViolationsFile = new File(coverageViolationsFileName)
            coverageViolationsFile.write(coveragesViolationsText)
        }

        //Update CSV file and save as new file
        String coverageFileNameCSV = coverageFileBaseName + '.csv'
        File coverageFileCSV = new File(coverageFileNameCSV)
        if ( ! coverageFileCSV.exists() ) {
            Output.logWarn("Warning: Missing apex test coverage report file ${coverageFileNameCSV}. Continuing without coverage checks.")
        }
        else {
            String coveragesViolationsText = ''
            coverageFileCSV.withReader { reader ->
                String line
                Integer lineCounter = 0
                while ((line = reader.readLine()) != null) {
                    if ( 0 == lineCounter ) {
                        coveragesViolationsText += line + '\n'
                    }
                    else {
                        Integer index = line.indexOf(',')
                        if ( 0 < index ) {
                            String className = line.substring(0, index)
                            if ( violatedClassNames.contains(className) ) {
                                coveragesViolationsText += line + '\n'
                            }
                        }
                    }
                    lineCounter++
                }
            }
            String coverageViolationsFileName = violatedCoverageReportFileBaseName + '.csv'
            File coverageViolationsFile = new File(coverageViolationsFileName)
            coverageViolationsFile.write(coveragesViolationsText)
        }

        //Update text file and save as new file
        String coverageFileNameText = coverageFileBaseName + '.txt'
        File coverageFileText = new File(coverageFileNameText)
        if ( ! coverageFileText.exists() ) {
            Output.logWarn("Warning: Missing apex test coverage report file ${coverageFileNameText}. Continuing without coverage checks.")
        }
        else {
            String coveragesViolationsText = ''
            Integer lineCounter = 0
            Pattern nonBorderLine = Pattern.compile(/^.*[a-zA-Z0-9]+.*$/)
            coverageFileText.withReader { reader ->
                String line
                String previousLine
                String previousBorderLine = null
                while ((line = reader.readLine()) != null) {
                    String lineUnChalked = Output.unChalk(line, true)
                    //Find the starting point
                    if (lineUnChalked.equals('=== Coverage Details')) {
                        coveragesViolationsText += line + '\n'
                        lineCounter = 1
                    }
                    else
                    if (1 == lineCounter) {
                        //Add the header line, but also potential border lines
                        coveragesViolationsText += line + '\n'

                        //If the line contains other characters than border characters,
                        //start inspecting for next border lines
                        if (line.matches(nonBorderLine)) {
                            lineCounter++
                        }
                    }
                    else
                    if (2 == lineCounter) {
                        //Add the next border line
                        if (!line.matches(nonBorderLine)) {
                            coveragesViolationsText += line + '\n'
                        }

                        //Start inspecting class names
                        lineCounter++
                    }
                    else
                    if (3 == lineCounter) {
                        //Check if it is not a border line
                        if ( line.matches(nonBorderLine) ) {
                            //Inspect for class names
                            Integer index = lineUnChalked.trim().indexOf(' ')
                            if ( 0 < index ) {
                                String className = lineUnChalked.trim().substring(0, index)
                                if (violatedClassNames.contains(className)) {
                                    //Insert first the previous border line
                                    if ( null != previousBorderLine ) {
                                        coveragesViolationsText += previousBorderLine + '\n'
                                        previousBorderLine = null
                                    }

                                    //Insert the line with the class name
                                    coveragesViolationsText += line + '\n'
                                }
                            }
                        }
                        else {
                            //It is a border line, make sure it is added before the next found class
                            previousBorderLine = line
                        }
                    }
                    previousLine = line
                }

                //Add the final border line
                if ( ! previousLine.matches(nonBorderLine) ) {
                    coveragesViolationsText += previousLine + '\n'
                }
            }
            String coverageViolationsFileName = violatedCoverageReportFileBaseName + '.txt'
            File coverageViolationsFile = new File(coverageViolationsFileName)
            coverageViolationsFile.write(coveragesViolationsText)
        }
        return violatedClassNames.size()
    }

    /**
     * Deletes a scratch org
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param scratchOrgUserName
     */
    static void deleteScratchOrg(ciConfig, jobConfig, Map<String, String> env, String baseDir, String scratchOrgUserName) {
        //Support workaround in case the scratch org creation limit has been reached.
        if (true) {
            String devHubUserName = ciConfig['orgs']['DevHub']['username']
            String[] command = [jobConfig['SFDX_COMMAND'],
                                'org:delete:scratch',
                                '--target-org',
                                scratchOrgUserName,
                                '--no-prompt',
                                '--json']

            int rc = ExecuteCommand.execCommandReturnExitCode(baseDir, Arrays.asList(command), env)
            if (rc != 0) {
                throw new RuntimeException('SFDX Scratch Org deletion failed: ' + rc)
            }
        }
        else {
            //Do not delete the scratch org if working with a hard-coded org.
            System.out.println('########################################################################')
            System.out.println('Scratch org creation limit reached, do not delete hard-coded scratch org')
            System.out.println('########################################################################')
        }
    }

    /**
     * Deploys a delta deployment package expected in '<baseDir>/temp/delta-package/<org>/<project>'
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param org
     * @param project
     * @param packageDir
     * @param checkOnly
     * @param validatedDeployRequestIds
     * @param tests
     * @param pollInterval
     * @param reportFile
     * @return deploy Ids
     */
    static List<String> deployDeltaDeploymentPackage(ciConfig, jobConfig, Map<String, String> env, String baseDir, String org, String project, String packageDir, Boolean checkOnly, List<String> validatedDeployRequestIds, String tests, String pollInterval, String reportFile) {

        String userName = ciConfig['orgs'][org]['username']
        String apiVersion = ciConfig['orgs'][org]['apiversion']
        String deployWait = ciConfig['orgs'][org]['wait_deploy']
        String rootDir = FileTools.joinPath([baseDir, project])

        if ((null == deployWait) || (deployWait.trim().isEmpty())) {
            deployWait = 30
        }

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:source:deploydeltapackage',
                            '--target-org',
                            userName,
                            //'--rootdir',
                            //root-Dir,
                            '--source-dir',
                            FileTools.joinPath([baseDir, 'temp', 'delta-package', org, project]),
                            '--package-dir',
                            packageDir,
                            '--org',
                            org]

        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if (null != tests) {
            commandList.add('--test-level')
            commandList.add('RunSpecifiedTests')
            SfdxCLI.addMultipleFlags(commandList, '--run-tests', tests)
        }
        if (null != apiVersion) {
            commandList.add('--api-version')
            commandList.add(apiVersion)
        }
        commandList.add('--wait')
        commandList.add(deployWait)
        if ((null != checkOnly) && (true == checkOnly)) {
            commandList.add('--check-only')
        }
        if ( (null != validatedDeployRequestIds) && (0 < validatedDeployRequestIds.size()) ) {
            commandList.add('--validated-deploy-request-ids')
            commandList.add(validatedDeployRequestIds.join(','))
        }
        commandList.add('--apex-test-result-formatters')
        commandList.add('json')
        commandList.add('--apex-test-result-formatters')
        commandList.add('text')
        commandList.add('--apex-test-result-formatters')
        commandList.add('csv')
        commandList.add('--coverage-formatters')
        commandList.add('json')
        commandList.add('--coverage-formatters')
        commandList.add('text')
        commandList.add('--coverage-formatters')
        commandList.add('csv')
        commandList.add('--coverage-formatters')
        commandList.add('cobertura')
        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }
        if ( (null != pollInterval) && (!pollInterval.trim().isEmpty()) ) {
            commandList.add('--poll-interval')
            commandList.add(pollInterval)
        }

        List<Object> result = ExecuteCommand.execCommand(rootDir, commandList, env)
        int rc = (int) result[0]
        String stdout = result[1]
        String stderr = result[2]
        List<String> deployIdsWithPackagePrefix = null
        if (((null != stdout) && (!stdout.isEmpty())) || ((null != stderr) && (!stderr.isEmpty()))) {
            File file = new File(reportFile)
            if (file.exists()) {
                file.delete()
            }
            if ((null != stdout) && (!stdout.isEmpty())) {
                file << 'STDOUT: ' + stdout

                //Find deploy ids from stdout
                deployIdsWithPackagePrefix = SfdxCLI.parseForIds(stdout, ['Deploy Id'])
            }
            //Sometimes meaningful messages are contained in stderr even if there is stdout.
            //else
            if ((null != stderr) && (!stderr.isEmpty())) {
                if ((null != stdout) && (!stdout.isEmpty())) {
                    file << '\n'
                }
                file << 'STDERR: ' + stderr
            }
        }

        if (rc != 0) {
            if (rc != 100) {
                throw new RuntimeException('Error: SFDX Delta package deployment failed: ' + rc)
            }
            else {
                throw new RuntimeException('Error: SFDX Delta package deployment failed: ' + rc + '. Check for deployment problems or failing Apex tests.')
            }
        }
        return deployIdsWithPackagePrefix
    }

    /**
     * Disable source tracking
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param filter
     * @param configDir
     * @param org
     * @param outputDir
     * @param ignoreConflicts default is false
     * @param disableSourceTracking Disable source tracking before retrieving, default is false
     */
    static void disableSourceTracking(ciConfig, jobConfig, Map<String, String> env, String baseDir, String org) {
        String userName = ciConfig['orgs'][org]['username']
        String apiVersion = ciConfig['orgs'][org]['apiversion']

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'org:disable:tracking',
                            '--target-org',
                            userName]

        List<String> commandList = new ArrayList<String>(Arrays.asList(command))

        int rc = ExecuteCommand.execCommandReturnExitCode(baseDir, commandList, env)
        if (rc != 0) {
            throw new RuntimeException('SFDX disable source tracking failed: ' + rc)
        }
    }

    /**
     * Find whether a folder does not contain any metadata component with a pattern / folder name.
     * @param baseDir the basedir
     * @param patterns the patterns to test
     * @param prefix
     * @return true if it does not contain any such metadata components
     */
    static boolean doesNotContainAnyComponentPatterns(String baseDir, String[] patterns, String prefix) {
        boolean doesNotContain = true
        new File(baseDir).eachDirRecurse() { file ->
            if (true == doesNotContain) {
                String prefixPattern = "${prefix}*"
                String prefixPatternTransformed = prefixPattern.replaceAll('\\.', '\\.').replaceAll('\\*', '[^\\/]+')
                prefixPatternTransformed = '^' + prefixPatternTransformed + '$'

                String fullPath = file.getAbsolutePath()
                fullPath = fullPath.replaceAll('\\\\', '/')
                String path = fullPath.replace(baseDir.replaceAll('\\\\', '/') + '/', '')

                if ( path.matches(prefixPatternTransformed) ) {
                    String dirName = file.getName()
                    if ( patterns.contains(dirName)) {
                        doesNotContain = false
                    }
                }
            }
        }
        return doesNotContain
    }

    /**
     * Exports the audit trail.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param org
     * @param baseDir
     * @param outputDir
     */
    static void exportAuditTrail(ciConfig, jobConfig, env, String org, String baseDir, String outputDir) {
        String userName = ciConfig['orgs'][org]['username']

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:org:getaudittrail',
                            '--target-org',
                            userName,
                            '--output-dir',
                            outputDir,
                            '--format',
                            'csv']
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if (null != ciConfig['orgs'][org]['wait_audittrail']) {
            commandList.add('--wait')
            commandList.add(Integer.toString((Integer)ciConfig['orgs'][org]['wait_audittrail']))
        }
        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        Map<String, String> envCopy = new HashMap<String, String>()
        for ( Map.Entry<String, String> entry : env.entrySet() ) {
            envCopy.put(entry.getKey(), entry.getValue())
        }
        if (null != ciConfig['orgs'][org]) {
            if ( null != ciConfig['orgs'][org]['exportaudittrailmaxfetch'] ) {
                envCopy.put('SF_ORG_MAX_QUERY_LIMIT', (String)ciConfig['orgs'][org]['exportaudittrailmaxfetch'])
            }
        }

        List<Object> result = ExecuteCommand.execCommand(baseDir, commandList, envCopy)
        int rc = (int) result[0]
        if (rc != 0) {
            throw new RuntimeException('SFDX Export audit trail failed: ' + rc)
        }
    }

    /**
     * Exports the login history.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param org
     * @param baseDir
     * @param outputDir
     */
    static void exportLoginHistory(ciConfig, jobConfig, env, String org, String baseDir, String outputDir) {
        String userName = ciConfig['orgs'][org]['username']

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:org:getloginhistory',
                            '--target-org',
                            userName,
                            '--output-dir',
                            outputDir,
                            '--format',
                            'csv']
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if (null != ciConfig['orgs'][org]['wait_loginhistory']) {
            commandList.add('--wait')
            commandList.add(Integer.toString((Integer)ciConfig['orgs'][org]['wait_loginhistory']))
        }
        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        Map<String, String> envCopy = new HashMap<String, String>()
        for ( Map.Entry<String, String> entry : env.entrySet() ) {
            envCopy.put(entry.getKey(), entry.getValue())
        }
        if (null != ciConfig['orgs'][org]) {
            if ( null != ciConfig['orgs'][org]['exportloginhistorymaxfetch'] ) {
                envCopy.put('SF_ORG_MAX_QUERY_LIMIT', (String)ciConfig['orgs'][org]['exportloginhistorymaxfetch'])
            }
        }

        List<Object> result = ExecuteCommand.execCommand(baseDir, commandList, envCopy)
        int rc = (int) result[0]
        if (rc != 0) {
            throw new RuntimeException('SFDX Export login history failed: ' + rc)
        }
    }

    /**
     * Executes a Post and Put rest request against a Salesforce org
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param method
     * @param url starts after the API version, and without a slash
     * @param bodyJson
     * @return response
     */
    static String executeRequest(ciConfig, jobConfig, env, String org, String method, String url, String bodyJson) {

        Map<String, String> orgInfo = orgInfos.get(org)
        if ( null == orgInfo) {
            throw new RuntimeException('Cannot run rest request for org ' + org + ' if not logged in.')
        }
        String completeURL = "${orgInfo.get('instanceUrl')}/services/data/v${orgInfo.get('apiVersion')}${url}"
        //Salesforce requires to use PATCH, but HttpURLConnection does not support it.
        //The typical workaround based on X-HTTP-Method-Override does not work for Salesforce.
        //Use the workaround from https://github.com/jesperfj/force-rest-api/blob/master/src/main/java/com/force/api/ForceApi.java
        if ( 'PATCH' == method ) {
            char sep = url.contains("?") ? '&' : '?';
            completeURL += "${sep}_HttpMethod=PATCH"
        }
        String token = orgInfo.get('accessToken')

        System.out.println('Execute request to ' + org + ' with method ' + method + ' to url ' + completeURL)

        HttpURLConnection con = (HttpURLConnection) new URL(completeURL).openConnection()
        //Avoid error "Invalid HTTP method: PATCH"
        //See https://stackoverflow.com/questions/25163131/httpurlconnection-invalid-http-method-patch
        con.setRequestMethod(('PATCH' != method) ? method : 'POST')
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
        if ( (HttpURLConnection.HTTP_OK == responseCode) ||
             (HttpURLConnection.HTTP_CREATED == responseCode) ||
             (HttpURLConnection.HTTP_ACCEPTED == responseCode) ||
             (HttpURLConnection.HTTP_NO_CONTENT == responseCode)) { //success
            BufferedReader in_ = new BufferedReader(new InputStreamReader(con.getInputStream()))
            String response = in_.lines().collect(Collectors.joining("\n"))
            //System.out.println(method + ' response: ' + response)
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
     * Exports the test results.
     * The junit report is stored into <outputDir>/junit/jUnit.xml.
     * The coverage report is stored into <outputDir>/coverage/text.txt
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param org
     * @param baseDir
     * @param outputDir
     * @param deployId
     */
    static void exportTestResults(ciConfig, jobConfig, env, String org, String baseDir, String outputDir, String deployId) {
        String userName = ciConfig['orgs'][org]['username']

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'project:deploy:report',
                            //'--target-org',
                            //userName,
                            '--job-id',
                            deployId,
                            '--junit',
                            '--coverage-formatters',
                            'text',
                            '--results-dir',
                            outputDir]
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        List<Object> result = ExecuteCommand.execCommand(baseDir, commandList, env)
        //Even if the command succeeds, but the deployment (or tests) not, the return code is non-zero
        //So ignore all errors.
        //int rc = (int) result[0]
        //if (rc != 0) {
        //    throw new RuntimeException('SFDX Export test results failed: ' + rc)
        //}

        //The jUnit output is in the temp folder as junit/junit.xml
        String jUnitPath = FileTools.joinPath([outputDir, 'junit', 'junit.xml'])
        File jUnitFile = new File(jUnitPath)
        if (jUnitFile.exists()) {
            System.out.println("Test results from ${outputDir}/junit/junit.xml:")
            jUnitFile.readLines().each { String line ->
                System.out.println(line)
            }
        }
        else {
            System.out.println("Could not find temp/junit/junit.xml to show test results")
        }

        //The coverage output is in the temp folder as coverage/test.txt
        String coveragePath = FileTools.joinPath([outputDir, 'coverage', 'text.txt'])
        File coverageFile = new File(coveragePath)
        if (coverageFile.exists()) {
            System.out.println("Coverage report from ${outputDir}/coverage/text.txt:")
            coverageFile.readLines().each { String line ->
                System.out.println(line)
            }
        }
        else {
            System.out.println("Could not find ${outputDir}/coverage/text.txt to show the coverage report")
        }
    }

    /**
     * Returns a link into the details of a deployment activity for an org and a specific deploy Id
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param org
     * @param id
     * @return
     */
    static String getUIDeployLink(ciConfig, jobConfig, Map<String, String> env, String org, String id) {
        Map<String, Object> orgInfos = getOrgInfos(org)
        if ( null == orgInfos ) {
            return null
        }
        //Remove the prefix from the Id
        String idOnly = id
        if ( id.contains(':')) {
            idOnly = id.substring(id.indexOf(':') + 1)
        }
        String instanceUrl = orgInfos.get('instanceUrl')
        String url = "${instanceUrl}/one/one.app#/alohaRedirect/changemgmt/monitorDeploymentsDetails.apexp?asyncId=${idOnly}"
        return url
    }

    /**
     * Returns a link into the details of a test run activity for an org and specific test run Id.
     * Attention: there is no way to provide a deep link to the test run, only to the page containing
     * all test runs. Hopefully this changes later
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param org
     * @param id
     * @return
     */
    static String getUITestLink(ciConfig, jobConfig, Map<String, String> env, String org, String id) {
        Map<String, Object> orgInfos = getOrgInfos(org)
        if ( null == orgInfos ) {
            return null
        }
        String instanceUrl = orgInfos.get('instanceUrl')
        String url = "${instanceUrl}/lightning/setup/ApexTestHistory/home"
        return url
    }

    /**
     * Determines build information for the latest version build for a package
     * Latest means from time point of view, not from version number!
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param devHubUserName
     * @param existingPackage
     * @return map with package2 version build
     */
    static Object getLatestPackageVersionBuild(ciConfig, jobConfig, Map<String, String> env, String baseDir, String devHubUserName, existingPackage) {
        String[] command = [jobConfig['SFDX_COMMAND'],
                            'package:version:list',
                            '--target-dev-hub',
                            devHubUserName,
                            '--packages',
                            existingPackage.Id,
                            '--concise',
                            '--order-by',
                            'CreatedDate',
                            '--json']

        boolean logToStdOut = false
        boolean logToStdErr = false
        if ( ( null != env.SFDXCLIFLAGS ) && ( -1 != env.SFDXCLIFLAGS.indexOf('--verbose') ) ) {
            logToStdOut = true
            logToStdErr = true
        }
        String rMsg = ExecuteCommand.execCommandReturnStdout(baseDir, Arrays.asList(command), env, logToStdOut, logToStdErr)
        JsonSlurper slurper = new JsonSlurper()
        Object rObj = slurper.parseText(rMsg)
        //System.out.println('Package version list result object is: ' + rObj)
        if (rObj.status != 0) {
            throw new RuntimeException('SFDX package version list failed: ' + rMsg)
        }
        Object lastPackageVersionBuild = rObj.result[rObj.result.size() - 1]
        System.out.println('Latest package version build for package ' + existingPackage['Id'] + ' is ' + lastPackageVersionBuild)
        return lastPackageVersionBuild
    }

    /**
     * Returns information for an org:
     * <ul>
     *     <li>Id</li>
     *     <li>accessToken</li>
     *     <li>instanceUrl</li>
     *     <li>username</li>
     *     <li>apiVersion</li>
     * </ul>
     * @param org
     * @return map with login infos, or null if not logged in.
     */
    static Map<String, Object> getOrgInfos(String org) {
        return orgInfos.get(org)
    }

    /**
     * Returns a list of existing SFDX packages
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param devHubUserName
     * @return
     */
    static Map<String, Object> getPackages(ciConfig, jobConfig, Map<String, String> env, String baseDir, String devHubUserName) {

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'package:list',
                            '--target-dev-hub',
                            devHubUserName,
                            '--json']

        boolean logToStdOut = false
        boolean logToStdErr = false
        if ( ( null != env.SFDXCLIFLAGS ) && ( -1 != env.SFDXCLIFLAGS.indexOf('--verbose') ) ) {
            logToStdOut = true
            logToStdErr = true
        }
        String rMsg = ExecuteCommand.execCommandReturnStdout(baseDir, Arrays.asList(command), env, logToStdOut, logToStdErr)
        JsonSlurper slurper = new JsonSlurper()
        Object rObj = slurper.parseText(rMsg)
        //System.out.println('Package list result object is: ' + rObj)
        if (rObj.status != 0) {
            throw new RuntimeException('SFDX package list failed: ' + rMsg)
        }

        //Convert it to a map
        Map<String, Object> packages = [:]
        if (null != rObj.result) {
            rObj.result.each { dxPackage ->
                packages.put(dxPackage['Name'].toString(), dxPackage)
            }
        }
        //System.out.prinln('Exising packages are: ' + packages)
        return packages
    }

    /**
     * Returns all users of an org with a specific mail address
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param org
     * @param emailAddress
     * @return map of ids to the user names, null if nothing has been found
     */
    static Map<String, String> getUsersByEmailAddress(ciConfig, jobConfig, Map<String, String> env, String org, String emailAddress) {
        String query = "SELECT Id,Username FROM User WHERE Email='${emailAddress}'".replaceAll(/ /, '+')
        String response = SfdxCLI.executeRequest(ciConfig, jobConfig, env, org, 'GET', '/query/?q=' + query, null)
        if ( response ) {
            JsonSlurper slurper = new JsonSlurper()
            Map<String, String> users = new HashMap<>()
            Object responseJson = slurper.parseText(response)
            if ( null != responseJson['records'] ) {
                responseJson['records'].each { record ->
                    users.put(record['Id'], record['Username'])
                }
            }
            return users
        }
        return null
    }

    /**
     * Installs a release
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param configDir
     * @param packageDir
     * @param org
     * @param pollInterval
     */
    static void installPackage(ciConfig, jobConfig, Map<String, String> env, String baseDir, String configDir, String packageDir, String org, String pollInterval) {
        String userName = ciConfig['orgs'][org]['username']
        String devHubUserName = ciConfig['orgs']['DevHub']['username']
        String apiVersion = ciConfig['orgs'][org]['apiversion']
        String installationKeysCredId = ciConfig['installationkeyscredid']
        String orgSpecificMetadataPassphraseCredId = ciConfig['orgs'][org]['orgSpecificMetadataPassphrasecredid']

        String installationKeyCred = env.get(installationKeysCredId)
        String orgSpecificMetadataPassphrase = env.get(orgSpecificMetadataPassphraseCredId)

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:package:install',
                            '--target-org',
                            userName,
                            '--target-dev-hub',
                            devHubUserName,
                            '--package-dir',
                            packageDir,
                            '--org',
                            org]
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if ((null != installationKeyCred) && (!installationKeyCred.trim().isEmpty())) {
            commandList.add('--installation-keys')
            commandList.add(installationKeyCred)
        }
        commandList.add('--api-version')
        commandList.add(apiVersion)
        if ((null != orgSpecificMetadataPassphrase) && (!orgSpecificMetadataPassphrase.trim().isEmpty())) {
            commandList.add('--org-specific-metadata-passphrase')
            commandList.add(orgSpecificMetadataPassphrase)
        }
        //--ignore-conflicts is needed for source tracking orgs to avoid conflict errors
        //when the same components are deployed twice.
        commandList.add('--ignore-conflicts')
        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }
        if ( (null != pollInterval) && (!pollInterval.trim().isEmpty()) ) {
            commandList.add('--poll-interval')
            commandList.add(pollInterval)
        }

        int rc = ExecuteCommand.execCommandReturnExitCode(baseDir, commandList, env)
        if (rc != 0) {
            throw new RuntimeException('SFDX package install failed: ' + rc)
        }
    }

    /**
     * Installs a release
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param configDir
     * @param devHub
     * @param org
     * @param checkOnly
     * @param filter
     * @param stepsToExecute
     * @param dependenciesToHandle
     * @param validatedDeployRequestIds
     * @param testLevel
     * @param runTests
     * @param pollInterval
     * @return deployIdsWithPackagePrefix
     */
    static List<String> installRelease(ciConfig, jobConfig, Map<String, String> env, String baseDir, String configDir, String devHub, String org, String checkOnly, String filter, String stepsToExecute, String dependenciesToHandle, String validatedDeployRequestIds, String testLevel, String runTests, String pollInterval) {

        String userName = ciConfig['orgs'][org]['username']
        String apiVersion = ciConfig['orgs'][org]['apiversion']
        String installationKeysCredId = ciConfig['installationkeyscredid']
        String orgSpecificMetadataPassphraseCredId = ciConfig['orgs'][org]['orgSpecificMetadataPassphrasecredid']
        String devHubUserName = (null != devHub) ? ciConfig['orgs'][devHub]['username'] : null
        String installWait = ciConfig['orgs'][org]['wait_install']

        if ((null == installWait) || (installWait.trim().isEmpty())) {
            installWait = 60
        }
        String installationKeyCred = env.get(installationKeysCredId)
        String orgSpecificMetadataPassphrase = env.get(orgSpecificMetadataPassphraseCredId)

        String gitUrlPattern = Git.getRepositoryUrl(ciConfig, CI.getRepositoryCredential(ciConfig), env.CI_CRED_TOKEN, ciConfig['repkeys']['release']['srcurlpatterns'])
        String gitTagPattern = null

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:release:install',
                            '--target-org',
                            userName]
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if (null != devHubUserName) {
            commandList.add('--target-dev-hub')
            commandList.add(devHubUserName)
        }
        commandList.add('--org')
        commandList.add(org)
        commandList.add('--git-url-pattern')
        commandList.add(gitUrlPattern)
        if ((null != gitTagPattern) && (!gitTagPattern.trim().isEmpty())) {
            commandList.add('--git-tag-pattern')
            commandList.add(gitTagPattern)
        }
        if ((null != installationKeyCred) && (!installationKeyCred.trim().isEmpty())) {
            commandList.add('--installation-keys')
            commandList.add(installationKeyCred)
        }
        commandList.add('--api-version')
        commandList.add(apiVersion)
        commandList.add('--wait')
        commandList.add(installWait)
        if ((null != orgSpecificMetadataPassphrase) && (!orgSpecificMetadataPassphrase.trim().isEmpty())) {
            commandList.add('--org-specific-metadata-passphrase')
            commandList.add(orgSpecificMetadataPassphrase)
        }
        if ((null != checkOnly) && (!checkOnly.trim().isEmpty()) && ('true' == checkOnly.toLowerCase())) {
            commandList.add('--check-only')
        }
        if ((null != filter) && (!filter.trim().isBlank())) {
            commandList.add('--filter')
            commandList.add(filter)
        }
        if ((null != stepsToExecute ) && (!stepsToExecute.trim().isEmpty()))  {
            commandList.add('--steps-to-execute')
            commandList.add(stepsToExecute)
        }
        if ((null != dependenciesToHandle ) && (!dependenciesToHandle.trim().isEmpty()))  {
            commandList.add('--dependencies-to-handle')
            commandList.add(dependenciesToHandle)
        }
        if ((null != validatedDeployRequestIds) && (!validatedDeployRequestIds.trim().isEmpty())) {
            commandList.add('--validated-deploy-request-ids')
            commandList.add(validatedDeployRequestIds)
        }
        if ((null != testLevel) && (!testLevel.trim().isEmpty())) {
            commandList.add('--test-level')
            commandList.add(testLevel)
        }
        if ((null != runTests) && (!runTests.trim().isEmpty())) {
            SfdxCLI.addMultipleFlags(commandList, '--run-tests', runTests)
        }

        //--ignore-conflicts is needed for source tracking orgs to avoid conflict errors
        //when the same components are deployed twice.
        commandList.add('--ignore-conflicts')

        commandList.add('--apex-test-result-formatters')
        commandList.add('json')
        commandList.add('--apex-test-result-formatters')
        commandList.add('text')
        commandList.add('--apex-test-result-formatters')
        commandList.add('csv')
        commandList.add('--coverage-formatters')
        commandList.add('json')
        commandList.add('--coverage-formatters')
        commandList.add('text')
        commandList.add('--coverage-formatters')
        commandList.add('csv')
        commandList.add('--coverage-formatters')
        commandList.add('cobertura')

        if ((null != configDir) && (!configDir.trim().isEmpty())) {
            commandList.add('--config-dir')
            commandList.add(configDir)
        }

        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        if ( (null != pollInterval) && (!pollInterval.trim().isEmpty()) ) {
            commandList.add('--poll-interval')
            commandList.add(pollInterval)
        }

        List<Object> result = ExecuteCommand.execCommand(baseDir, commandList, env)
        int rc = (int) result[0]
        String stdout = result[1]
        String stderr = result[2]
        List<String> deployIdsWithPackagePrefix = null
        if ( (null != stdout) && (!stdout.isEmpty()) ) {
            //Find deploy ids from stdout
            if ((null != checkOnly) && (!checkOnly.trim().isEmpty()) && ('true' == checkOnly.toLowerCase())) {
                deployIdsWithPackagePrefix = SfdxCLI.parseForIds(stdout, ['Validated deploy request Id'])
            }
            else {
                deployIdsWithPackagePrefix = SfdxCLI.parseForIds(stdout, ['Deploy Id'])
            }
        }

        if (rc != 0) {
            throw new RuntimeException('SFDX release install failed: ' + rc)
        }
        return deployIdsWithPackagePrefix
    }

    /**
     * Checks whether approval is required for a PR.
     * The check happens based on <configBranch>/skipapproval configuration.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param configBranch
     * @param packageDirectories
     * @return
     */
    static String isApprovalRequired(ciConfig, jobConfig, env, String configBranch, Object packageDirectories) {
        String filterType = null
        Object cf = null
        if ( (null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]) &&
             (null != ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['skipapproval']) ) {
            filterType = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['skipapproval']['filtertype']
            cf = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['skipapproval']['componentfolders']
        }

        String[] componentFolders = (null != cf) ? cf as String[] : null
        String message = null

        if ( (null != filterType) && (null != componentFolders) ) {
            if ( ('no-one-exists' != filterType) && ('only-those-exist' != filterType) ) {
                throw new RuntimeException("The configuration for checks whether approval is required is wrong. The filter type '${filterType}' is neither 'no-one-exists' nor 'only-those-exist'.")
            }

            packageDirectories.each { packageDirectory ->
                boolean packageDirExists = new File(packageDirectory.absAnalyzeDir).exists()
                if ( (null == message) && (true == packageDirExists) ) {
                    if ('no-one-exists' == filterType) {
                        //If there is e.g. any Apex class or trigger, approval is required.
                        if (false == SfdxCLI.doesNotContainAnyComponentPatterns(packageDirectory.absAnalyzeDir, componentFolders, '*/*/')) {
                            message = "The package in path ${packageDirectory.path} contains at least one folder that requires approval."
                        }
                    }
                    else
                    if ('only-those-exist' == filterType) {
                        //If there are other components than e.g. only layouts, approval is required.
                        if (false == SfdxCLI.containsOnlyComponentPatterns(packageDirectory.absAnalyzeDir, componentFolders, '*/*/')) {
                            message = "The package in path ${packageDirectory.path} also contains at least one folder that requires approval."
                        }
                    }
                }
            }
        }
        else {
            message = "There is no configuration to detect whether approval is required. Default is 'approval is required'."
        }
        return message
    }

    /**
     * Checkout a pool member
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param org
     * @param days
     * @return
     */
    static Object listOrgExpireries(ciConfig, jobConfig, env, String baseDir, String org, String days) {
        String userName = (null != ciConfig['orgs'][org]) ? ciConfig['orgs'][org]['username'] : org

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:org:listorgexpiries',
                            '--target-dev-hub',
                            userName]
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if ((null != days) && (!days.trim().isEmpty())) {
            commandList.add('--days')
            commandList.add(days.trim())
        }
        commandList.add('--json')
        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        String rMsg = ExecuteCommand.execCommandReturnStdout(baseDir, commandList, env)
        JsonSlurper slurper = new JsonSlurper()
        Object rObj = slurper.parseText(rMsg)
        //System.out.println('List org expiries result object is: ' + rObj)
        if (rObj.status != 0) {
            throw new RuntimeException('List org expiries failed: ' + rMsg)
        }

        return rObj.result
    }

    /**
     * Loads a json file with tree import.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param org
     * @param dataFileToLoad
     * @param loadPlan
     */
    static void loadDataTree(ciConfig, jobConfig, Map<String, String> env, String baseDir, String org, String dataFileToLoad, boolean loadPlan ) {
        String userName = ciConfig['orgs'][org]['username']
        String apiVersion = ciConfig['orgs'][org]['apiversion']

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'data:import:tree',
                            '--target-org',
                            userName]
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if ( (null == loadPlan) || (false == loadPlan) ) {
            commandList.add('--files')
            commandList.add(dataFileToLoad)
        }
        else {
            commandList.add('--plan')
            commandList.add(dataFileToLoad)
        }
        if ( (null != apiVersion) && (!apiVersion.trim().isEmpty()) ) {
            commandList.add('--api-version')
            commandList.add(apiVersion)
        }
        int rc = ExecuteCommand.execCommandReturnExitCode(baseDir, commandList, env)
        if (rc != 0) {
            throw new RuntimeException('Failed to load data from ' + dataFileToLoad + ': ' + rc)
        }
    }

    /**
     * Login into standard org (sandbox or production)
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param path
     * @param org
     */
    static void loginIntoOrg(ciConfig, jobConfig, Map<String, String> env, String path, String org) {
        String consumerKeyCredId = ciConfig['orgs'][org]['connectedappconsumerkeycredid']
        String jwtKeyFileCredId = ciConfig['orgs'][org]['connectedappjwtkeyfilecredid']
        String instanceUrl = ciConfig['orgs'][org]['instanceurl']
        String userName = ciConfig['orgs'][org]['username']
        String apiVersion = ciConfig['orgs'][org]['apiversion']

        //Set the audience URL for org:login:jwt to https://login|test.salesforce.com
        //which is needed if the login url is different
        if ( (null != ciConfig['orgs'][env.ORG]) && (null != ciConfig['orgs'][env.ORG]['audienceurl']) ) {
            env.SF_AUDIENCE_URL = ciConfig['orgs'][env.ORG]['audienceurl']
        }

        System.out.println('Login into org ' + org + ' as user with name ' + userName + ' using a connected app')
        String[] command = [jobConfig['SFDX_COMMAND'],
                            'org:login:jwt',
                            '--client-id',
                            env.get(consumerKeyCredId),
                            '--jwt-key-file',
                            env.get(jwtKeyFileCredId),
                            '--username',
                            userName,
                            '--instance-url',
                            instanceUrl]

        //The following code results in some orgs often in 'JwtGrantError: We encountered a JSON web token error, which is likely not an issue with Salesforce CLI. Here is the error...'
        //There seems to be no solution except trying again
        //Stdout is even not returned for this error so must use generic return code.
        //int rc = ExecuteCommand.execCommandReturnExitCode(path, Arrays.asList(command))
        //return rc
        int retryCount = 10
        int rc = -1
        while ((0 != rc) && (0 < retryCount)) {
            rc = ExecuteCommand.execCommandReturnExitCode(path, Arrays.asList(command), env)
            retryCount--
            if (rc != 0) {
                if (0 < retryCount) {
                    System.out.println("Try again after error; assuming error is 'JwtGrantError'; there are " + retryCount + ' additional tries')
                    Thread.sleep(5000)
                }
            }
            else {
                System.out.println('Login successfully.')
            }
        }
        if (rc != 0) {
            throw new RuntimeException('Failed to login into org ' + org + ': ' + rc)
        }

        //Now cash login details
        System.out.println('Get login details for ' + org)
        command = [jobConfig['SFDX_COMMAND'],
                   'org:display',
                   '--target-org',
                   userName,
                   '--json']
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if ( null != apiVersion ) {
            commandList.add('--api-version')
            commandList.add(apiVersion)
        }
        String rMsg = ExecuteCommand.execCommandReturnStdout(path, commandList, env, false)
        if ( ! rMsg.trim().isEmpty() ) {
            JsonSlurper slurper = new JsonSlurper()
            Object rObj = slurper.parseText(rMsg)
            if (rObj.status != 0) {
                throw new RuntimeException('Getting login details failed: ' + rMsg)
            }
            Map<String, String> orgInfo = new HashMap<>()
            orgInfo.put('Id', rObj.result.id)
            orgInfo.put('accessToken', rObj.result.accessToken)
            orgInfo.put('instanceUrl', rObj.result.instanceUrl)
            orgInfo.put('username', rObj.result.username)
            orgInfo.put('apiVersion', rObj.result.apiVersion)

            orgInfos.put(org, orgInfo)
        }
    }

    /**
     * Logout from all orgs
     * This is as login information are cached, and the cache might not be updated
     * if there is already a login for the same user. Update would be required
     * if the client id of the key file changes.
     * @param ciConfig
     * @param jobConfig
     * @param env
     */
    static void logoutFromAllOrgs(ciConfig, jobConfig, Map<String, String> env) {

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'org:logout',
                            '--all',
                            '--no-prompt']
        /*int rc = */ ExecuteCommand.execCommandReturnExitCode(env.WORKSPACE, Arrays.asList(command), env)
        //if (rc != 0) {
        //    throw new RuntimeException('Failed to logout from all orgs: ' + rc)
        //}

        //Reset information about authenticated orgs
        orgInfos = new HashMap<>()
    }

    /**
     * Parses a string for ids.
     * It expects a heading line like below:
     *  Type      Id
     *  │ Type        │ Id              │
     * followed by a section separator like below
     *  ------ --------------------------------------------
     *  ├─────────────┼─────────────────┤
     * followed by a line that starts with the type of the key followed by the key itself
     *  Deploy Id DemoDXInt/DemoDX/force-app:0Af... │
     *  │ Deploy Id │ DemoDXInt/DemoDX/force-app:0Af... │
     *  Validation deploy request Id 0Af0E000034IZnuSAG
     *  │ Validation deploy request Id │ 0Af... │
     *  Test run Id 707...
     *  │ Test run Id │ 707... │
     * @param toParse
     * @param keys
     * @return
     */
    static List<String> parseForIds(String toParse, List<String> keys) {
        int idSectionStarted = 0
        List<String> ids = null
        toParse.split(/\n/).each { line ->
            line = Output.unChalk(line, true)
            if ( line.matches(/^\s*Type\s+Id\s*$/) ) {
                idSectionStarted = 1
            }
            else {
                if ( 1 == idSectionStarted ) {
                    //Ignore next line containing dashes
                    idSectionStarted = 2
                }
                else
                if ( 2 == idSectionStarted ) {
                    boolean lineStartsWithKey = false
                    for ( def key in keys) {
                        if ( line.trim().startsWith(key)) {
                            if ( null == ids ) {
                                ids = []
                            }
                            ids.push(line.substring(key.length() + 2).trim())
                            break
                        }
                    }
                }
                else {
                    idSectionStarted = 0
                }
            }
        }
        return ids
    }

    /**
     * Prepares the branches to back-promote a merge request into a development org
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param org
     * @param targetUserName
     * @param baseBranchName
     * @param featureBranchName
     * @param mergeCommit
     */
    static int prepareBackPromotionBranches(ciConfig, jobConfig, Map<String, String> env, String baseDir, String org, String targetUserName, String baseBranchName, String featureBranchName, String mergeCommit) {

        //Pushing branches in ASFDXTools requires setting some config variables.
        Git.setPushConfig(ciConfig, jobConfig, env, baseDir)

        //Getting the remote repository
        //This might contain authentication information
        String repository = (String)ciConfig['repkeys'][env.SRC_REP_KEY]['srcrep']
        String repUrl = Git.getRepositoryUrl(ciConfig, CI.getRepositoryCredential(ciConfig), env.CI_CRED_TOKEN, repository)

        //Error (1): Pushing to https://gitlab.com/asfdevopsdemodxgitlab/demodx.git
        //remote: You are not allowed to push code to this project.
        //fatal: unable to access 'https://gitlab.com/asfdevopsdemodxgitlab/demodx.git/': The requested URL returned error: 403
        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:source:backpromote',
                            '--target-org',
                            targetUserName,
                            //'--rootdir',
                            //root-Dir,
                            '--temp-dir',
                            env.ABSTEMPDIR,
                            '--config-dir',
                            baseDir,
                            '--base-branch',
                            baseBranchName,
                            '--feature-branch',
                            featureBranchName,
                            '--merge-commit',
                            mergeCommit,
                            '--push-to',
                            repUrl,
                            '--existing-branches',
                            'reuse'
        ]

        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if (null != org) {
            commandList.add('--org')
            commandList.add(org)
        }

        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        int rc = ExecuteCommand.execCommandReturnExitCode(baseDir, commandList, env)
        //if (rc != 0) {
        //    throw new RuntimeException('SFDX prepare back promotion branches failed: ' + rc)
        //}

        return rc
    }

    /**
     * Resolve dependencies of a SFDX project for an org
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param packageDir
     * @param org
     * @param devHubUserName
     * @param targetUserName
     * @param deployCompInOtherRep
     * @param deployCompInSameRep
     * @param deployCompInSameProject
     * @param pollInterval
     */
    static void resolveDependencies(ciConfig, jobConfig, Map<String, String> env, String baseDir, String packageDir, String org, String devHubUserName, String targetUserName, Boolean deployCompInOtherRep, Boolean deployCompInSameRep, Boolean deployCompInSameProject, String pollInterval) {

        String installationKeysCredId = ciConfig['installationkeyscredid']
        String installationKeys = env.get(installationKeysCredId)

        String repUrl = Git.getRepositoryUrl(ciConfig, CI.getRepositoryCredential(ciConfig), env.CI_CRED_TOKEN, ciConfig['repkeys']['release']['srcurlpatterns'])

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:project:dependency:resolve',
                            '--target-dev-hub',
                            devHubUserName,
                            '--target-org',
                            targetUserName,
                            '--git-url-pattern',
                            repUrl]

        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if (null != packageDir) {
            commandList.add('--package-dir')
            commandList.add(packageDir)
        }
        if (null != org) {
            commandList.add('--org')
            commandList.add(org)
        }
        if (deployCompInOtherRep) {
            commandList.add('--deploy-other-rep=true')
        }
        else {
            commandList.add('--deploy-other-rep=false')
        }
        if (deployCompInSameRep) {
            commandList.add('--deploy-same-rep')
        }
        if (deployCompInSameProject) {
            commandList.add('--deploy-same-project')
        }
        if ((null != installationKeys) && (!installationKeys.trim().isEmpty())) {
            commandList.add('--installation-keys')
            commandList.add(installationKeys)
        }
        if ( ( null == org ) || ( ! org.toLowerCase().contains('prod') ) ) {
            commandList.add('--test-level')
            commandList.add('NoTestRun')
        }

        //--ignore-conflicts is needed for source tracking orgs to avoid conflict errors
        //when the same components are deployed twice.
        commandList.add('--ignore-conflicts')

        if ( (null != pollInterval) && (!pollInterval.trim().isEmpty()) ) {
            commandList.add('--poll-interval')
            commandList.add(pollInterval)
        }

        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        int rc = ExecuteCommand.execCommandReturnExitCode(baseDir, commandList, env)
        if (rc != 0) {
            throw new RuntimeException('SFDX resolve dependencies failed: ' + rc)
        }
    }

    /**
     * Retrieve metadata from an org
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param filter
     * @param configDir
     * @param org
     * @param outputDir
     * @param ignoreConflicts default is false
     */
    static void retrieve(ciConfig, jobConfig, Map<String, String> env, String baseDir, String filter, String configDir, String org, String outputDir, boolean ignoreConflicts = false) {
        String userName = ciConfig['orgs'][org]['username']
        String apiVersion = ciConfig['orgs'][org]['apiversion']

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:source:retrieve',
                            '--target-org',
                            userName,
                            '--filter',
                            filter,
                            '--config-dir',
                            configDir,
                            '--output-dir',
                            outputDir,
                            '--api-version',
                            apiVersion]

        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if (baseDir == outputDir) {
            commandList.add('--allow-overwrite')
        }
        if (null != ciConfig['orgs'][org]['wait_retrieve']) {
            commandList.add('--wait')
            commandList.add(Integer.toString((Integer)ciConfig['orgs'][org]['wait_retrieve']))
        }
        if ( ignoreConflicts ) {
            commandList.add('--ignore-conflicts')
        }
        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        int rc = ExecuteCommand.execCommandReturnExitCode(baseDir, commandList, env)
        if (rc != 0) {
            throw new RuntimeException('SFDX retrieve failed: ' + rc)
        }
    }

    /**
     * Runs Apex tests
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param org
     * @param apiVersion
     * @param testLevel
     * @param runTests If testLevel is RunSpecifiedTests, it can contain test classes, if it is RunTestSuites, it can contain test suites.
     * @param createCodeCoverage
     * @param createDetailedCoverage
     * @param pollInterval
     * @param debugLogPollInterval
     * @param reportFile
     * @return
     */
    static List<String> runApexTests(ciConfig, jobConfig, Map<String, String> env, String baseDir, String org, String apiVersion, String testLevel, String runTests, String createCodeCoverage, String createDetailedCoverage, String pollInterval, String debugLogPollInterval, String reportFile) {

        //Use the real user name if there is an org configuration, but
        //if there is no configuration (scratch orgs), use the org name itself.
        String userName = (null != ciConfig['orgs'][org]) ? ciConfig['orgs'][org]['username'] : org
        String testWait = (null != ciConfig['orgs'][org]) ? ciConfig['orgs'][org]['wait_test'] : null

        if ((null == testWait) || (testWait.trim().isEmpty())) {
            testWait = 15
        }

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:apex:test:run',
                            '--target-org',
                            userName,
                            '--org',
                            org]

        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if (null != apiVersion) {
            commandList.add('--api-version')
            commandList.add(apiVersion)
        }

        if ((null != testLevel) && (!testLevel.trim().isEmpty())) {
            commandList.add('--test-level')
            commandList.add(testLevel)
        }
        if ((null != runTests) && (!runTests.trim().isEmpty())) {
            if ( 'RunSpecifiedTests' == testLevel ) {
                SfdxCLI.addMultipleFlags(commandList, '--tests', runTests)
            }
            else
            if ( 'RunTestSuites' == testLevel ) {
                SfdxCLI.addMultipleFlags(commandList, '--suite-names', runTests)
            }
        }

        if ( (null != createCodeCoverage) && (!createCodeCoverage.trim().isEmpty()) ) {
            if ( 'true' == createCodeCoverage.trim().toLowerCase() ) {
                commandList.add('--code-coverage')
            }
        }
        else
        if ( (null != ciConfig['orgs'][org] ) &&
             (null != ciConfig['orgs'][org]['createcodecoverage']) ) {
            if ( true == ciConfig['orgs'][org]['createcodecoverage'] ) {
                commandList.add('--code-coverage')
            }
        }

        if ( (null != createDetailedCoverage) && (!createDetailedCoverage.trim().isEmpty()) ) {
            if ( 'true' == createDetailedCoverage.trim().toLowerCase() ) {
                commandList.add('--detailed-coverage')
            }
        }
        else
        if ( (null != ciConfig['orgs'][org] ) &&
             (null != ciConfig['orgs'][org]['createdetailedcoverage']) ) {
            if ( true == ciConfig['orgs'][org]['createdetailedcoverage'] ) {
                commandList.add('--detailed-coverage')
            }
        }
        commandList.add('--wait')
        commandList.add(testWait)

        commandList.add('--output-dir')
        commandList.add(FileTools.joinPath([env.ABSSOURCEDIR, 'temp']))

        commandList.add('--apex-test-result-formatters')
        commandList.add('json')
        commandList.add('--apex-test-result-formatters')
        commandList.add('text')
        commandList.add('--apex-test-result-formatters')
        commandList.add('csv')
        commandList.add('--apex-test-result-formatters')
        commandList.add('junit')
        commandList.add('--coverage-formatters')
        commandList.add('json')
        commandList.add('--coverage-formatters')
        commandList.add('text')
        commandList.add('--coverage-formatters')
        commandList.add('csv')
        commandList.add('--coverage-formatters')
        commandList.add('cobertura')

        if ( (null != pollInterval) && (!pollInterval.trim().isEmpty()) ) {
            commandList.add('--poll-interval')
            commandList.add(pollInterval)
        }

        if ( (null != debugLogPollInterval) && (!debugLogPollInterval.trim().isEmpty()) ) {
            commandList.add('--debug-log-poll-interval')
            commandList.add(debugLogPollInterval)
        }

        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        List<Object> result = ExecuteCommand.execCommand(baseDir, commandList, env)
        int rc = (int) result[0]
        String stdout = result[1]
        String stderr = result[2]
        List<String> testRunIds = null
        if (((null != stdout) && (!stdout.isEmpty())) || ((null != stderr) && (!stderr.isEmpty()))) {
            File file = new File(reportFile)
            if (file.exists()) {
                file.delete()
            }
            if ((null != stdout) && (!stdout.isEmpty())) {
                file << 'STDOUT: ' + stdout
                //Find test run ids from stdout
                testRunIds = SfdxCLI.parseForIds(stdout, ['Test run Id'])
            }
            //Sometimes meaningful messages are contained in stderr even if there is stdout.
            //else
            if ((null != stderr) && (!stderr.isEmpty())) {
                if ((null != stdout) && (!stdout.isEmpty())) {
                    file << '\n'
                }
                file << 'STDERR: ' + stderr
            }
        }
        if (rc != 0) {
            //If the command succeeded, but there are test errors,
            //and the job should succeed despite of the errors,
            //log only a warning.
            if (rc != 100) {
                throw new RuntimeException('SFDX run Apex tests failed: ' + rc)
            }
            else {
                if ( (null != ciConfig['apex'] ) &&
                     (null != ciConfig['apex']['continueafterfailingtests']) &&
                     (true != ciConfig['apex']['continueafterfailingtests']) ) {
                    throw new RuntimeException('Error: SFDX run Apex tests failed: ' + rc + '. Check for failing Apex tests.')
                }
                else {
                    Output.logWarn('Warning: SFDX run Apex tests failed: ' + rc + '. Check for failing Apex tests.')
                    if ( null == jobConfig['SUCCESSWARNING'] ) {
                        jobConfig['SUCCESSWARNING'] = 'Warning: SFDX run Apex tests failed: ' + rc + '. Check for failing Apex tests.'
                    }
                    else {
                        jobConfig['SUCCESSWARNING'] += '; Warning: SFDX run Apex tests failed: ' + rc + '. Check for failing Apex tests.'
                    }
                }
            }
        }

        return testRunIds
    }

    /**
     * Runs Ligthning Web Component tests
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param reportFile
     */
    static void runLWCTests(ciConfig, jobConfig, Map<String, String> env, String baseDir, String reportFile) {

        //We have to switch to Node 25 Docker container, but in this
        //version LWC tests can no longer be setup. The following error appears:
        //@salesforce/cli: Installing plugin @salesforce/sfdx-plugin-lwc-test@1.2.1... installed v1.2.1
        //TypeError: Cannot read properties of undefined (reading 'prototype')
        Output.logWarn("Warning: For security reasons, Node as been updated to 25.9.0-alpine. But with that version, setting up LWC tests fails with error 'TypeError: Cannot read properties of undefined (reading 'prototype')'. Skip LWC tests for now.,")
        if (true) {
            return
        }

        //Setup the LWC tests.
        //This cannot happen in a Docker container as it is expected to be executed
        //in a SFDX project.
        String[] command = [jobConfig['SFDX_COMMAND'],
                            'force:lightning:lwc:test:setup']

        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        int rc = ExecuteCommand.execCommandReturnExitCode(baseDir, commandList, env)
        if (rc != 0) {
            Output.logWarn("Warning: 'sf force:lightning:lwc:test:setup' failed. Ignoring this and continue.")
        }

        command = [jobConfig['SFDX_COMMAND'],
                   'force:lightning:lwc:test:run']
        List<Object> result = ExecuteCommand.execCommand(baseDir, Arrays.asList(command), env)
        rc = (int) result[0]
        String stdout = result[1]
        String stderr = result[2]
        if (((null != stdout) && (!stdout.isEmpty())) || ((null != stderr) && (!stderr.isEmpty()))) {
            File file = new File(reportFile)
            if (file.exists()) {
                file.delete()
            }
            if ((null != stdout) && (!stdout.isEmpty())) {
                file << 'STDOUT: ' + stdout
                //Already done by ExecuteCommand.execCommand: System.out.println('STDOUT: ' + stdout)
            }
            //Sometimes meaningful messages are contained in stderr even if there is stdout.
            //else
            if ((null != stderr) && (!stderr.isEmpty())) {
                if ((null != stdout) && (!stdout.isEmpty())) {
                    file << '\n'
                }
                file << 'STDERR: ' + stderr
                //Already done by ExecuteCommand.execCommand: System.out.println('STDERR: ' + stderr)
            }
        }
        if (rc != 0) {
            if ( (null != ciConfig['lightning-webccomponenttests']) &&
                 (null != ciConfig['lightning-webccomponenttests']['failforerrors']) &&
                 (true == ciConfig['lightning-webccomponenttests']['failforerrors']) ) {
                throw new RuntimeException('Error: Lightning Web Component tests failed: ' + rc)
            }
            else {
                Output.logWarn('Warning: Lightning Web Component tests failed: ' + rc)
            }
        }
    }

    /**
     * Sets information for an org.
     * See #getOrgInfos()
     * @param org
     * @param orgInfos map with login infos, or null if not logged in.
     */
    static void setOrgInfos(String org, Map<String, Object> orgInfos) {
        this.orgInfos.put(org, orgInfos)
    }

    /**
     * Updates the tag and version number of a package version build
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param devHubUserName
     * @param existingPackageVersionBuild
     * @param installationKeyCredId
     * @param tag
     */
    static void updatePackageVersionBuild(ciConfig, jobConfig, Map<String, String> env, Object packageDirectory, String devHubUserName, String installationKeyCredId, String tag) {

        String baseDir = packageDirectory.sourceDir
        Object packageVersionBuild = packageDirectory.latestPackageVersionBuild
        String packageVersionId = packageVersionBuild["Id"]
        String packageVersionName = packageDirectory.versionName
        if ( null != packageVersionName ) {
            packageVersionName = packageVersionName.replaceAll('%MAJOR%', packageVersionBuild['MajorVersion'].toString())
            packageVersionName = packageVersionName.replaceAll('%MINOR%', packageVersionBuild['MinorVersion'].toString())
            packageVersionName = packageVersionName.replaceAll('%PATCH%', packageVersionBuild['PatchVersion'].toString())
            packageVersionName = packageVersionName.replaceAll('%BUILD%', packageVersionBuild['BuildNumber'].toString())
        }

        String installationKeys = env.get(installationKeyCredId)

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'package:version:update',
                            '--package',
                            packageVersionId,
                            '--installation-key',
                            installationKeys,
                            '--tag',
                            tag,
                            '--version-name',
                            packageVersionName,
                            '--target-hub-org',
                            devHubUserName,
                            '--json']

        boolean logToStdOut = false
        boolean logToStdErr = false
        if ( ( null != env.SFDXCLIFLAGS ) && ( -1 != env.SFDXCLIFLAGS.indexOf('--verbose') ) ) {
            logToStdOut = true
            logToStdErr = true
        }
        String rMsg = ExecuteCommand.execCommandReturnStdout(baseDir, Arrays.asList(command), env, logToStdOut, logToStdErr)
        JsonSlurper slurper = new JsonSlurper()
        Object rObj = slurper.parseText(rMsg)

        //System.out.println('Package version update result object is: ' + rObj)
        if (rObj.status != 0) {
            throw new RuntimeException('SFDX package version update failed: ' + rMsg)
        }
    }

    /**
     * Updates a scratch org pool
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param org
     * @return
     */
    static Object updatePool(ciConfig, jobConfig, Map<String, String> env, String baseDir, String org) {
        String userName = (null != ciConfig['orgs'][org]) ? ciConfig['orgs'][org]['username'] : org

        String[] command = [jobConfig['SFDX_COMMAND'],
                            'asfdx:org:updatepool',
                            '--target-dev-hub',
                            userName,
                            '--repository-key',
                            env.SRC_REP_KEY,
                            '--branch',
                            env.BRANCH,
                            '--org-definition-file',
                            env.ORGDEFINITIONFILE]
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if (env.USERDEFINITIONFILE && (!env.USERDEFINITIONFILE.trim().isEmpty())) {
            commandList.add('--user-definition-file')
            commandList.add(env.USERDEFINITIONFILE.trim())
        }
        if (env.POSTFIX && (!env.POSTFIX.trim().isEmpty())) {
            commandList.add('--post-fix')
            commandList.add(env.POSTFIX.trim())
        }
        if (env.POOLSIZE && (!env.POOLSIZE.trim().isEmpty())) {
            commandList.add('--pool-size')
            commandList.add(env.POOLSIZE.trim())
        }
        if (env.NONAMESPACE && env.NONAMESPACE.trim().equals('true')) {
            commandList.add('--no-namespace')
        }
        if (env.NOANCESTORS && env.NOANCESTORS.trim().equals('true')) {
            commandList.add('--no-ancestors')
        }
        if (env.CLIENTID && (!env.CLIENTID.trim().isEmpty())) {
            commandList.add('--client-id')
            commandList.add(env.CLIENTID.trim())
        }
        if (env.DURATIONDAYS && (!env.DURATIONDAYS.trim().isEmpty())) {
            commandList.add('--duration-days')
            commandList.add(env.DURATIONDAYS.trim())
        }
        if (env.CONTAINS && (!env.CONTAINS.trim().isEmpty())) {
            commandList.add('--contains')
            commandList.add(env.CONTAINS.trim())
        }
        if (env.IPRANGES && (!env.IPRANGES.trim().isEmpty())) {
            commandList.add('--ip-ranges')
            commandList.add(env.IPRANGES.trim())
        }
        commandList.add('--json')

        List<String> sfdxCLIFlags = ((String) jobConfig['SFDXCLIFLAGS']).trim().split(/\s+/, 0)
        for (String sfdxCLIFlag : sfdxCLIFlags) {
            if (!sfdxCLIFlag.trim().isEmpty()) {
                commandList.add(sfdxCLIFlag.trim())
            }
        }

        String rMsg = ExecuteCommand.execCommandReturnStdout(baseDir, commandList, env)
        JsonSlurper slurper = new JsonSlurper()
        Object rObj = slurper.parseText(rMsg)
        //System.out.println('Update pool result object is: ' + rObj)
        if (rObj.status != 0) {
            throw new RuntimeException('Updating pool failed: ' + rMsg)
        }

        return rObj.result
    }
}