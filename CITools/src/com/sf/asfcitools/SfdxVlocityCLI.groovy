package com.sf.asfcitools

import groovy.json.JsonSlurper

class SfdxVlocityCLI {

    /**
     * Compares Vlocity data in an org with branch content
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param projectName
     * @param org
     * @return compare result
     */
    static String compareOrgWithBranch(ciConfig, jobConfig, Map<String, String> env, String baseDir, String projectName, String org) {
        //Copy project to temporary directory
        String sourceDir = FileTools.joinPath([baseDir, projectName])
        String targetDir = FileTools.joinPath([baseDir, 'temp', 'retrieve-vl', projectName])

        FileTools.copyDir(FileTools.joinPath([sourceDir, 'jobs']), FileTools.joinPath([targetDir, 'jobs']))
        if ( new File(FileTools.joinPath([sourceDir, 'steps'])).exists() ) {
            FileTools.copyDir(FileTools.joinPath([sourceDir, 'steps']), FileTools.joinPath([targetDir, 'steps']))
        }

        //Retrieve content based on temporary directory
        String job = FileTools.joinPath(['jobs', 'ci.yaml'])
        String outputFile = FileTools.joinPath([env.get("ABSTEMPDIR"), 'retrieved-vl.txt'])
        retrieve(ciConfig, jobConfig, env, targetDir, job, org, outputFile)

        //Compare current directory with temporary directory
        sourceDir = FileTools.joinPath([baseDir, projectName, 'datapacks'])
        String tempDir = FileTools.joinPath([baseDir, 'temp'])
        String compareResult = Git.comparePathes(ciConfig, jobConfig, env, sourceDir, FileTools.joinPath([targetDir, 'datapacks']), tempDir)
        if ( null != compareResult) {
            File file = new File(FileTools.joinPath([env.get("ABSTEMPDIR"), 'compareorgbranch-vl.txt']))
            if ( file.exists()) {
                file.delete()
            }
            file << compareResult
        }
        return compareResult
    }

    /**
     * Creates a delta deployment package with version information provided in Jenkins job
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param projectName
     * @param versionRange
     * @return the folder containing the deployment package
     */
    static String createDeltaDeploymentPackage(ciConfig, jobConfig, Map<String, String> env, String baseDir, String projectName, String versionRange) {
        if ( ( null == versionRange ) || (0 == versionRange.length())) {
            //If there is no version range, simply use existing files folder
            return FileTools.joinPath([baseDir, projectName])
        }
        else {
            //If there is a version range, use this to get modified files from Git history
            String dataPacksDir = FileTools.joinPath([projectName, 'datapacks']).replace('\\', '/')
            Map<String, String> fileNames = Git.getModifiedFiles(ciConfig, jobConfig, env, baseDir, versionRange)

            //Find out the file names to handle
            //Deleted files are not covered.
            List<String> modifiedFileNames = []
            for (fileName_ in fileNames) {
                String fileName = fileName_.key.replace('\\', '/')
                String changeType = fileName_.value
                if ( 'D' != changeType ) {
                    if ( fileName.startsWith(dataPacksDir) ) {
                        modifiedFileNames.add(fileName.substring(dataPacksDir.length()+1))
                    }
                }
            }

            //Copy all files inside the directory of a changed file
            modifiedFileNames = modifiedFileNames.sort()
            String sourceDir = FileTools.joinPath([baseDir,  dataPacksDir])
            Set<String> folderNames = new HashSet<String>()
            String separator = '/'
            String targetDir = FileTools.joinPath([baseDir, 'temp', 'delta-package-vl', dataPacksDir])
            for (fileName in modifiedFileNames) {
                String folderName = fileName.substring(0, fileName.lastIndexOf(separator))
                if ( ! folderNames.contains(folderName)) {
                    folderNames.add(folderName)
                    FileTools.copyDir(FileTools.joinPath([sourceDir, folderName]), FileTools.joinPath([targetDir, folderName]))
                }
            }
            sourceDir = FileTools.joinPath([baseDir, projectName])
            targetDir = FileTools.joinPath([baseDir, 'temp', 'delta-package-vl', projectName])
            FileTools.copyDir(FileTools.joinPath([sourceDir, 'jobs']), FileTools.joinPath([targetDir, 'jobs']))
            if ( new File(FileTools.joinPath([sourceDir, 'steps'])).exists() ) {
                FileTools.copyDir(FileTools.joinPath([sourceDir, 'steps']), FileTools.joinPath([targetDir, 'steps']))
            }

            return targetDir
        }
    }

    /**
     * Deploys a delta deployment package expected in '<baseDir>/temp/delta-package-vl'
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param org
     * @param outputFile
     */
    static void deployDeltaDeploymentPackage(ciConfig, jobConfig, Map<String, String> env, String baseDir, String org, String outputFile) {
        String userName = ciConfig['orgs'][org]['username']

        String[] command = [jobConfig['VLOCITY_COMMAND'],
                            '--simpleLogging',
                            '-sfdx.username',
                            userName,
                            '-job',
                            FileTools.joinPath(['jobs', 'ci.yaml'])]

        File file = new File(outputFile)
        if ( file.exists() ) {
            file.delete()
        }

        //noinspection GroovyConstantIfStatement
        if ( true ) {
            List<String> c = new ArrayList<String>(Arrays.asList(command))
            c.add('cleanOrgData')
            if ( 0 != execCommand(baseDir, c, outputFile, env)) {
                throw new RuntimeException('Vlocity cleanOrgData failed.' + ((null == outputFile) ? '' : ' See ' + outputFile + ' for errors.'))
            }
        }
        //noinspection GroovyConstantIfStatement
        if ( true ) {
            List<String> c = new ArrayList<String>(Arrays.asList(command))
            c.add('refreshProject')
            if ( 0 != execCommand(baseDir, c, outputFile, env)) {
                throw new RuntimeException('Vlocity refreshProject failed.' + ((null == outputFile) ? '' : ' See ' + outputFile + ' for errors.'))
            }
        }
        //noinspection GroovyConstantIfStatement
        if ( true ) {
            List<String> c = new ArrayList<String>(Arrays.asList(command))
            c.add('packUpdateSettings')
            if ( 0 != execCommand(baseDir, c, outputFile, env)) {
                throw new RuntimeException('Vlocity packUpdateSettings failed.' + ((null == outputFile) ? '' : ' See ' + outputFile + ' for errors.'))
            }
        }
        //noinspection GroovyConstantIfStatement
        if ( true ) {
            List<String> c = new ArrayList<String>(Arrays.asList(command))
            c.add('packDeploy')
            if ( 0 != execCommand(baseDir, c, outputFile, env)) {
                throw new RuntimeException('Vlocity packDeploy failed.' + ((null == outputFile) ? '' : ' See ' + outputFile + ' for errors.'))
            }
        }
    }

    /**
     * Installs a Vlocity release based on the release descriptor
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param releaseDescriptorName
     * @param org
     * @param outputFile
     */
    static void installRelease(ciConfig, jobConfig, Map<String, String> env, String baseDir, String releaseDescriptorName, String org, String outputFile) {

        File file = new File(FileTools.joinPath([baseDir, releaseDescriptorName]))
        if ( (! file.exists()) || (! file.isFile()) ) {
            throw new RuntimeException('Missing Vlocity release descriptor in ' + FileTools.joinPath([baseDir, releaseDescriptorName]))
        }
        JsonSlurper slurper = new JsonSlurper()
        Object releaseDescriptor = slurper.parse(file)
        String repUrlPattern = ciConfig['repkeys']['release']['srcurlpatterns']
        String repName = releaseDescriptor['repository']
        String repTag = releaseDescriptor['tag']
        String repPath = null
        if ( repUrlPattern.contains('%PROJECTNAME_LOWER%')) {
            repPath = repUrlPattern.replace('%PROJECTNAME_LOWER%', repName.toLowerCase())
        }
        else
        if ( repUrlPattern.contains('%PROJECTNAME%')) {
            repPath = repUrlPattern.replace('%PROJECTNAME%', repName)
        }
        String repRelDir = FileTools.joinPath([baseDir, 'temp', 'projects-vl'])

        //Clone Vlocity project repository
        File baseDirFile = new File(repRelDir)
        if ( baseDirFile.exists()) {
            System.out.println('Delete old Vlocity folder ' + repRelDir)
            baseDirFile.deleteDir()
        }
        System.out.println('Create source Vlocity folder ' + repRelDir)
        baseDirFile.mkdir()

        Git.checkout(ciConfig, jobConfig, env, repRelDir, repPath, repTag)

        //Create a Vlocity delta package
        String vlocitySourceDir = createDeltaDeploymentPackage(ciConfig, jobConfig, env, repRelDir, releaseDescriptor['project'], releaseDescriptor['versionRange'])

        //Deploy the delta package
        if (new File(FileTools.joinPath([vlocitySourceDir, 'datapacks']))) {
            System.out.println('Deploy Vlocity delta deployment package to ' + org)
            System.out.println('-------------------------------------------')
            deployDeltaDeploymentPackage(ciConfig, jobConfig, env, vlocitySourceDir, org, outputFile)
        }
        else {
            System.out.println('Skip deployment as there is nothing to deployment in ' + vlocitySourceDir)
        }
    }

    /**
     * Retrieves Vlocity data from an org.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param job
     * @param org
     * @param outputFile If not null, STDERR and STDOUT of the command output are written into this file.
     */
    @SuppressWarnings('unused')
    static void retrieve(ciConfig, jobConfig, Map<String, String> env, String baseDir, String job, String org, String outputFile) {
        String userName = ciConfig['orgs'][org]['username']

        String[] command = [jobConfig['VLOCITY_COMMAND'],
                            '--simpleLogging',
                            '-sfdx.username',
                            userName,
                            '-job',
                            job]

        //Delete a previous file
        File file = new File(outputFile)
        if ( file.exists() ) {
            file.delete()
        }

        //Create the parent directory if needed
        file.getParentFile().mkdirs();

        //noinspection GroovyConstantIfStatement
        if ( true ) {
            List<String> c = new ArrayList<String>(Arrays.asList(command))
            c.add('cleanOrgData')
            if ( 0 != execCommand(baseDir, c, outputFile, env)) {
                throw new RuntimeException('Vlocity cleanOrgData failed.' + ((null == outputFile) ? '' : ' See ' + outputFile + ' for errors.'))
            }
        }
        //noinspection GroovyConstantIfStatement
        if ( true ) {
            List<String> c = new ArrayList<String>(Arrays.asList(command))
            c.add('packUpdateSettings')
            if ( 0 != execCommand(baseDir, c, outputFile, env)) {
                throw new RuntimeException('Vlocity packUpdateSettings failed.' + ((null == outputFile) ? '' : ' See ' + outputFile + ' for errors.'))
            }
        }
        //noinspection GroovyConstantIfStatement
        if ( true ) {
            List<String> c = new ArrayList<String>(Arrays.asList(command))
            c.add('packExport')
            if ( 0 != execCommand(baseDir, c, outputFile, env)) {
                //throw new RuntimeException('Vlocity packExport failed.' + ((null == outputFile) ? '' : ' See ' + outputFile + ' for errors.'))
                Output.logWarn('Warning: Vlocity packExport failed. This error is ignored.' + ((null == outputFile) ? '' : ' See ' + outputFile + ' for errors.'))
            }
        }
    }

    /**
     * Validate local Vlocity data
     * I assume the org is more or less not used...
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param org
     * @param outputFile If not null, STDERR and STDOUT of the command output are written into this file.
     */
    @SuppressWarnings('unused')
    static void validateLocalData(ciConfig, jobConfig, Map<String, String> env, String baseDir, String org, String outputFile) {
        String userName = ciConfig['orgs'][org]['username']

        String[] command = [jobConfig['VLOCITY_COMMAND'],
                            '--simpleLogging',
                            '-sfdx.username',
                            userName,
                            '-job',
                            FileTools.joinPath(['jobs', 'ci.yaml']),
                            'validateLocalData']

        int rc = execCommand(baseDir, Arrays.asList(command), outputFile, env)
        if (rc != 0) {
            throw new RuntimeException('Vlocity validateLocalData failed.' + ((null == outputFile) ? '' : ' See ' + outputFile + ' for errors.'))
        }
    }

    /**
     * Executes a command and stores STDOUT and STDERR into the output file
     * @param baseDir
     * @param c
     * @param outputFile
     * @param env
     * @return
     */
    private static int execCommand(String baseDir, List<String> c, String outputFile, Map<String, String> env) {
        List<Object> result = ExecuteCommand.execCommand(baseDir, c, env)
        int rc = (int) result[0]
        String stdout = result[1]
        String stderr = result[2]
        if ( ( ( null != stdout ) && ( ! stdout.isEmpty())) || ( ( null != stderr) && ( ! stderr.isEmpty()))) {
            File file = new File(outputFile)
            file << 'STDOUT:'
            file << stdout
            file << 'STDERR:'
            file << stderr
        }
        return rc
    }
}
