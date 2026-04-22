package com.sf.asfcitools

class Git {
    /**
     * Returns the base URL used to access Git services
     * @param ciConfig
     * @param userName
     * @param password
     */
    static String getBaseUrl(ciConfig,
                             userName,
                             password) {
        String baseURL = ciConfig['git']['url_protocol']
        baseURL += '://'
        if ( null != userName ) {
            baseURL += userName.replace('@', '%40')
        }
        if ( null != password ) {
            baseURL += ':' + password
        }
        if ( ( null != userName ) || (null != password) ) {
            baseURL += '@'
        }
        baseURL += ciConfig['git']['url_base']

        return baseURL
    }

    /**
     * Returns the URL to access a repository
     * @param ciConfig
     * @param userName
     * @param password
     * @param repository
     */
    static String getRepositoryUrl(ciConfig,
                                   userName,
                                   password,
                                   repository ) {
        String baseURL = getBaseUrl(ciConfig, userName, password)
        String repositoryUrl = baseURL + '/' + CI.getAPIRepositoryName(repository)
        return repositoryUrl
    }

    /**
     * Checks out a repository.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDirName
     * @param repository
     * @param branch
     * @param singleBranch
     * @param depth
     */
    static void checkout(ciConfig, jobConfig, Map<String, String> env, String baseDirName, String repository, String branch, Boolean singleBranch = false, Integer depth = null) {
        String repUrl = getRepositoryUrl(ciConfig, CI.getRepositoryCredential(ciConfig), env.CI_CRED_TOKEN, repository)

        Git.setConfig(ciConfig, jobConfig, env, baseDirName)

        //Directory should be new, so it is always clean
        //ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'clean'], env)
        if ( ! singleBranch ) {
            if ( null == depth ) {
                ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'clone', '-b', branch, repUrl, baseDirName], env)
            }
            else {
                ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'clone', '-b', branch, '--depth', depth.toString(), repUrl, baseDirName], env)
            }
        }
        else {
            if ( null == depth ) {
                ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'clone', '-b', branch, '--single-branch', repUrl, baseDirName], env)
            }
            else {
                ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'clone', '-b', branch, '--single-branch', '--depth', depth.toString(), repUrl, baseDirName], env)
            }
        }
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'checkout', branch], env)
    }

    /**
     * Checks out the source repository.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDirName
     * @param repository
     * @param branch
     */
    static void checkoutSrc(ciConfig, jobConfig, Map<String, String> env, String baseDirName, String repository, String branch) {
        Git.setConfig(ciConfig, jobConfig, env, baseDirName)

        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'clean', '-f'], env)
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'fetch', 'origin', '+' + branch], env)
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'checkout', branch], env)
    }

    /**
     * Sparce-checks out the source repository.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDirName
     * @param repository
     * @param projectName
     * @param tag
     */
    static void checkoutSrcSparse(ciConfig, jobConfig, Map<String, String> env, String baseDirName, String repository, String projectName, String tag) {
        String repUrl = getRepositoryUrl(ciConfig, CI.getRepositoryCredential(ciConfig), env.CI_CRED_TOKEN, repository)

        File repositoryDir = new File(baseDirName)
        if(!repositoryDir.exists()) {
            repositoryDir.mkdirs();
        }

        Git.setConfig(ciConfig, jobConfig, env, baseDirName)

        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'init'], env)
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'remote', 'add', 'origin', repUrl], env)
        //ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'config', 'core.sparseCheckout', 'true'], env)
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'sparse-checkout', 'init'], env)
        File sparceConfig = new File(FileTools.joinPath([baseDirName, '.git', 'info', 'sparse-checkout']))
        sparceConfig << "/${projectName}/*.json\n"
        sparceConfig << "/${projectName}/steps/\n"
        if(!repositoryDir.getParentFile().exists()) {
            repositoryDir.getParentFile().mkdirs()
        }
        //Fails with syntax errors for the checkout rules
        //ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'sparse-checkout', 'set', '/' + projectName + '/*.json'], env)
        //ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'sparse-checkout', 'set', '!/' + projectName + '/*'], env)

        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'pull', '--depth=1', 'origin', tag], env)
    }

    /**
     * Checks out the source into the directory specified as baseDir and merges the feature branch.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDirName
     * @param prAuthor
     */
    static void checkoutSrcAndMerge(ciConfig, jobConfig, Map<String, String> env, String baseDirName, String prAuthor) {
        String message = "Merge '" + env.FROM_BRANCH +"' commit '" + env.FROM_HASH + "' into '" + env.TO_BRANCH + "' on behalf of '" + prAuthor + "'"

        Git.setConfig(ciConfig, jobConfig, env, baseDirName)

        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'fetch', 'origin', '+' + env.TO_BRANCH], env)
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'checkout', env.TO_BRANCH], env)
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'merge', '--no-ff', env.FROM_HASH, '-m', message], env)
    }

    /**
     * Pushes changes to a repository
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDirName
     * @param repository
     * @param branch
     * @return the commit Id
     */
    @SuppressWarnings('unused')
    static String push(ciConfig, jobConfig, Map<String, String> env, String baseDirName, String repository, String branch) {
        String repUrl = getRepositoryUrl(ciConfig, CI.getRepositoryCredential(ciConfig), env.CI_CRED_TOKEN, repository)

        Git.setPushConfig(ciConfig, jobConfig, env, baseDirName)

        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'push', repUrl, 'HEAD:' + branch], env)

        //Get latest commit Id
        String rMsg = ExecuteCommand.execCommandReturnStdout(baseDirName, [jobConfig['GIT_COMMAND'], 'rev-parse', 'HEAD'], env)
        if ( ( null != rMsg ) && ( ! rMsg.trim().isEmpty() ) ) {
            String commitId = rMsg.trim()
            return commitId
        }
        return null
    }

    /**
     * Adds, commits and pushes a repository
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDirName
     * @param repository
     * @param branch
     * @param comment
     * @return the commit Id
     */
    static String commitAndPush(ciConfig, jobConfig, Map<String, String> env, String baseDirName, String repository, String branch, String comment) {
        String repUrl = getRepositoryUrl(ciConfig, CI.getRepositoryCredential(ciConfig), env.CI_CRED_TOKEN, repository)

        Git.setPushConfig(ciConfig, jobConfig, env, baseDirName)

        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'add', '.'], env )

        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'commit', '-m', comment], env )
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'push', repUrl, 'HEAD:' + branch], env)

        //Get latest commit Id
        String rMsg = ExecuteCommand.execCommandReturnStdout(baseDirName, [jobConfig['GIT_COMMAND'], 'rev-parse', 'HEAD'], env)
        if ( ( null != rMsg ) && ( ! rMsg.trim().isEmpty() ) ) {
            String commitId = rMsg.trim()
            return commitId
        }
        return null
    }

    /**
     * Adds, commits and pushes a repository if there are changes, else skips it
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDirName
     * @param repository
     * @param branch
     * @param comment
     * @return the commit Id
     */
    static String commitAndPushIfChanged(ciConfig, jobConfig, Map<String, String> env, String baseDirName, String repository, String branch, String comment) {
        String repUrl = getRepositoryUrl(ciConfig, CI.getRepositoryCredential(ciConfig), env.CI_CRED_TOKEN, repository)

        Git.setPushConfig(ciConfig, jobConfig, env, baseDirName)

        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'add', '.'], env )

        String rMsg = ExecuteCommand.execCommandReturnStdout(baseDirName, [jobConfig['GIT_COMMAND'], 'diff', '--oneline', '--name-status', 'HEAD', '--', '.'], env)
        if ( ( null != rMsg ) && ( ! rMsg.trim().isEmpty() ) ) {
            ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'commit', '-m', comment], env )
            ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'push', repUrl, 'HEAD:' + branch], env)

            //Get latest commit Id
            rMsg = ExecuteCommand.execCommandReturnStdout(baseDirName, [jobConfig['GIT_COMMAND'], 'rev-parse', 'HEAD'], env)
            if ( ( null != rMsg ) && ( ! rMsg.trim().isEmpty() ) ) {
                String commitId = rMsg.trim()
                return commitId
            }
            return null
        }
        else {
            System.out.println('Nothing to commit')
            return null
        }
    }

    /**
     * Returns a list of modified files from a Git repository
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param dir1
     * @param dir2
     * @param tempDir
     * @return string containing compare result
     */
    @SuppressWarnings('unused')
    static String comparePathes(ciConfig, jobConfig, Map<String, String> env, String dir1, String dir2, String tempDir) {

        String resultText = null

        File fileDir1 = new File(dir1)
        File fileDir2 = new File(dir2)
        if ( ( ! fileDir1.exists() ) && (! fileDir2.exists())) {
            //both do not exist
            //equals
            String changeText = 'both directories ' + dir1 + ' and ' + dir2 + ' do not exist'
            resultText = changeText
        }
        else
        if ( ! fileDir1.exists() ) {
            //dir1 does not exist, but dir2
            //added
            String changeText = 'directory ' + dir1 + ' does not exist, but ' + dir2 + ' was added in org'
            resultText = changeText
        }
        else
        if ( ! fileDir2.exists()) {
            //dir1 exist, but not dir2
            //removed
            String changeText = 'directory ' + dir1 + ' exists, but ' + dir2 + ' was removed in org'
            resultText = changeText
        }
        else {
            List<Object> result = ExecuteCommand.execCommand(dir1, [jobConfig['GIT_COMMAND'], 'diff',  '--name-status', '--no-renames', '--no-index', dir1, dir2], env)
            int rc = (int) result[0]
            String stdout = result[1]
            //noinspection GroovyUnusedAssignment
            String stderr = result[2]

            if (rc != 0) {
                List<String> compareResult = stdout.split('\\r?\\n|\\r')
                resultText = ''
                compareResult.each { diffLine ->
                    def groups = diffLine.split(/\s*?\t\s*?/, 2)
                    def diffType = groups[0].trim()
                    def diffFile = groups[1].trim()
                    def changeText =  diffType.startsWith('A') ? 'added in org' : diffType.startsWith('D') ? 'removed in org' : 'changed in org (or any other change)'
                    if ( 0 < resultText.length() ) {
                        resultText += '\n'
                    }
                    resultText += diffFile + ' is ' + changeText
                }
            }
            else {
                System.out.println('Git diff did not find differences')
            }
        }
        return resultText
    }

    /**
     * Stores information about modified files from a Git repository into an output file
     * @param workingDir
     * @param env
     * @param versionRange
     * @param outputFileName
     * @return hash with modified file names as keys and the modification type from git as value (e.g. m for modified)
     */
    @SuppressWarnings('unused')
    static void exportModifiedFiles(String workingDir, Map<String, String> env, String versionRange, String outputFileName) {

        String[] command = [env.get('GIT_COMMAND'),
                            'diff',
                            '-U0',
                            '--ignore-cr-at-eol']

        List<String> c = new ArrayList<String>(Arrays.asList(command))
        if ((-1 == versionRange.indexOf(' ')) && (-1 == versionRange.indexOf('..'))) {
            String fromVersion = versionRange.trim()
            c.add(fromVersion)
        }
        else
        if ( -1 != versionRange.indexOf(' ') ) {
            String fromVersion = versionRange.substring(0, versionRange.indexOf(' ')).trim()
            String toVersion = versionRange.substring(versionRange.indexOf(' ') + 1).trim()
            c.add(fromVersion)
            c.add(toVersion)
        }
        else {
            c.add(versionRange)
        }
        c.add('--')

        String stdout = ExecuteCommand.execCommandReturnStdout(workingDir, c, env, false)
        File outputFile = new File(outputFileName)
        if ( outputFile.exists() ) {
            outputFile.delete()
        }
        outputFile << stdout
    }

    /**
     * Gets the commit Id for head of the local repository.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @return commit Id or null
     */
    static String getCommitIdForHead(ciConfig, jobConfig, Map<String, String> env, String baseDir) {
        String[] command = [jobConfig['GIT_COMMAND'],
                            'rev-parse',
                            'HEAD']
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))

        List<Object> result = ExecuteCommand.execCommand(baseDir, commandList, env, false, false)
        int rc = (int) result[0]
        String stdout = result[1]
        //String stderr = result[2]

        if ( 0 == rc ) {
            //ref is a tag
            return stdout.trim()
        }
        return null
    }

    /**
     * Gets the commit Id from a ref using the local repository.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param ref string
     * @return commit Id or null if ref is invalid
     */
    static String getCommitIdForRef(ciConfig, jobConfig, Map<String, String> env, String baseDir, String ref) {

        String[] command = [jobConfig['GIT_COMMAND'],
                            'rev-parse',
                            '--verify',
                            '--quiet',
                            ref]
        List<String> commandList = new ArrayList<String>(Arrays.asList(command))

        List<Object> result = ExecuteCommand.execCommand(baseDir, commandList, env, false, false)
        //int rc = (int) result[0]
        String stdout = result[1]
        //String stderr = result[2]

        if ( (null != stdout) && (! stdout.isEmpty()) ) {
            //ref is either a branch or a commit.
            if ( stdout == ref ) {
                //ref has the same value as the command result, so it must be a commit
                //TODO: In theory, a branch could have the same name as a commit. It would be wrong in that case.
                return ref
            }
            else {
                //ref has a different value than the command result, so it must be a branch name
                //stdout should now contain the commit Id
                return stdout.trim()
            }
        }
        else {
            //ref is either a tag or invalid
            String[] command2 = [jobConfig['GIT_COMMAND'],
                                'tag',
                                '--points-at',
                                ref]
            List<String> commandList2 = new ArrayList<String>(Arrays.asList(command2))

            List<Object> result2 = ExecuteCommand.execCommand(baseDir, commandList2, env, false, false)
            int rc2 = (int) result2[0]
            String stdout2 = result2[1]
            //String stderr2 = result2[2]

            if ( (0 == rc2) && (stdout2 == ref) ) {
                //ref is a tag
                return stdout2.trim()
            }
        }

        return null
    }

    /**
     * Returns a list of modified files from a Git repository
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param versionRange
     * @return hash with modified file names as keys and the modification type from git as value (e.g. m for modified)
     */
    @SuppressWarnings('unused')
    static Map<String, String> getModifiedFiles(ciConfig, jobConfig, Map<String, String> env, String baseDir, String versionRange) {

        String[] command = [jobConfig['GIT_COMMAND'],
                            'diff',
                            '--oneline',
                            '--name-status',
                            '--no-renames']

        List<String> c = new ArrayList<String>(Arrays.asList(command))
        //noinspection GroovyEmptyStatementBody
        if ( null != versionRange ) {
        }
        if ((-1 == versionRange.indexOf(' ')) && (-1 == versionRange.indexOf('..'))) {
            String fromVersion = versionRange.trim()
            c.add(fromVersion)
        }
        else
        if ( -1 != versionRange.indexOf(' ') ) {
            String fromVersion = versionRange.substring(0, versionRange.indexOf(' ')).trim()
            String toVersion = versionRange.substring(versionRange.indexOf(' ') + 1).trim()
            c.add(fromVersion)
            c.add(toVersion)
        }
        else {
            c.add(versionRange)
        }
        c.add('--')

        String stringResult = ExecuteCommand.execCommandReturnStdout(baseDir, c, env, false)

        //The result should be the same as for the main SFDX project delta package so
        //there is no need to create an additional log file containing the diff result
        Map<String, String> fileNames = [:]
        stringResult = stringResult.trim()
        if ( 0 < stringResult.length() ) {
            stringResult.split('\n').each { line ->
                String changeType = line.substring(0, 1)
                String modifiedFile = line.substring(1).trim()
                fileNames.put(modifiedFile, changeType)
            }
        }

        return fileNames
    }

    /**
     * Initializes an empty repository
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDirName
     * @param repository
     */
    static void initEmptyRepository(ciConfig, jobConfig, Map<String, String> env, String baseDirName, String repository) {
        String repUrl = getRepositoryUrl(ciConfig, CI.getRepositoryCredential(ciConfig), env.CI_CRED_TOKEN, repository)

        Git.setConfig(ciConfig, jobConfig, env, baseDirName)
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'init'], env)
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'remote', 'add', 'origin', repUrl], env)
    }

    /**
     * Sets the git config for pushes
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDirName
     */
    static void setConfig(ciConfig, jobConfig, Map<String, String> env, String baseDirName) {
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'config', '--global', 'user.email', ciConfig['git']['cred_mail']], env)
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'config', '--global', 'user.name', ciConfig['git']['cred_name']], env )
    }

    /**
     * Sets the git config for pushes
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDirName
     */
    static void setPushConfig(ciConfig, jobConfig, Map<String, String> env, String baseDirName) {
        Git.setConfig(ciConfig, jobConfig, env, baseDirName)

        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'config', '--global', 'push.default', 'simple'], env )
        if ( null != ciConfig['git']['https.postBuffer'] ) {
            ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'config', '--global', 'http.postBuffer', ciConfig['git']['http.postBuffer']], env)
        }
        if ( null != ciConfig['git']['https.postBuffer'] ) {
            ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'config', '--global', 'http.postBuffer', ciConfig['git']['https.postBuffer']], env )
        }
    }

    /**
     * Tags a repository
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDirName
     * @param repository
     * @param tag
     */
    static void tag(ciConfig, jobConfig, Map<String, String> env, String baseDirName, String repository, String tag) {
        String repUrl = getRepositoryUrl(ciConfig, CI.getRepositoryCredential(ciConfig), env.CI_CRED_TOKEN, repository)

        Git.setConfig(ciConfig, jobConfig, env, baseDirName)

        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'config', '--global', 'push.default', 'simple'], env )
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'tag', tag], env)
        ExecuteCommand.execCommandFail(baseDirName, [jobConfig['GIT_COMMAND'], 'push', repUrl, tag], env)
    }
}
